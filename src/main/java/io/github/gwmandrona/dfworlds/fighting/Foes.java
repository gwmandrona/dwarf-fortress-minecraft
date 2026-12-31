package io.github.gwmandrona.dfworlds.fighting;

import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import io.github.gwmandrona.dfworlds.hunt.Wounds;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;

/** Enemies who know moves: every named fighter with a weapon, and some of the others. */
public final class Foes {
	private static final double USUAL_SHARE = 0.2;
	private static final int NAMED = 2;
	/** Ticks between two moves of the same enemy. */
	private static final int PAUSE = 130, MORE = 110;
	private static final double CROWD = 8;

	private static final Map<Mob, Windup> WINDING = new WeakHashMap<>();
	/** For tests and for the command. */
	private static final Map<Mob, List<Move>> TAUGHT = new WeakHashMap<>();

	private Foes() {
	}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof PathfinderMob mob && CreatureModule.isDfLevel(level) && canLearn(mob)) {
				arm(mob);
			}
		});
	}

	private static void arm(PathfinderMob mob) {
		((MobAccessor) mob).dfworlds$goals().addGoal(1, new UseMove(mob));
	}

	private static boolean canLearn(Mob mob) {
		Role role = MobRoles.of(mob);
		return role == Role.SOLDIER || role == Role.BANDIT || role == Role.GOBLIN || role == Role.UNDEAD && NamedCreatures.figureId(mob) >= 0;
	}

	private static Strength strength(ServerLevel level) {
		return level.getGameRules().get(WorldSettings.SKILLED_FOE_STRENGTH);
	}

	/** The same for the same enemy, as long as they keep their weapon. */
	static List<Move> movesOf(Mob mob) {
		List<Move> taught = TAUGHT.get(mob);
		if (taught != null) {
			return taught;
		}
		if (!(mob.level() instanceof ServerLevel level) || !level.getGameRules().get(WorldSettings.SKILLED_FOES) || !canLearn(mob) || mob.isBaby()) {
			return List.of();
		}
		boolean named = NamedCreatures.figureId(mob) >= 0;
		Random random = new Random(mob.getUUID().getLeastSignificantBits() * 31 + 5);
		if (random.nextDouble() >= (named ? 1 : strength(level).odds(USUAL_SHARE))) {
			return List.of();
		}
		Weapon weapon = Fighting.weaponOf(mob.getMainHandItem());
		if (weapon == null || weapon == Weapon.SHIELD) {
			return List.of();
		}
		List<Move> all = new ArrayList<>(Move.ofFoes(weapon));
		Collections.shuffle(all, random);
		return all.subList(0, Math.min(all.size(), named ? NAMED : 1));
	}

	public static boolean isSkilled(Mob mob) {
		return !movesOf(mob).isEmpty();
	}

	/** Lets an enemy use exactly these from now on. Not saved. */
	static void teach(PathfinderMob mob, List<Move> moves) {
		if (!canLearn(mob)) {
			arm(mob);
		}
		TAUGHT.put(mob, moves);
	}

	static boolean isWindingUp(Mob mob) {
		return WINDING.containsKey(mob);
	}

	/** Shows a sign, and does the move after it. Call {@link #go} each tick. */
	static void begin(Mob mob, LivingEntity target, Move move, Weapon weapon, double strength) {
		WINDING.put(mob, new Windup(mob, target, move, weapon, strength));
	}

	/** @return true while the sign can be seen */
	static boolean go(Mob mob) {
		Windup now = WINDING.get(mob);
		if (now != null && !now.tick()) {
			WINDING.remove(mob);
		}
		return WINDING.containsKey(mob);
	}

	private static final class UseMove extends Goal {
		private final PathfinderMob mob;
		private long next;

		private UseMove(PathfinderMob mob) {
			this.mob = mob;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
			next = mob.level().getGameTime() + 40 + mob.getRandom().nextInt(MORE);
		}

		@Override
		public boolean canUse() {
			LivingEntity target = mob.getTarget();
			if (target == null || mob.level().getGameTime() < next || !target.isAlive() || Combatants.cannotStrike(mob) || Combatants.isWeak(mob) || Wounds.isReeling(mob) || Surrender.hasSurrendered(mob)) {
				return false;
			}
			return pick(target) != null;
		}

		private Move pick(LivingEntity target) {
			Weapon weapon = Fighting.weaponOf(mob.getMainHandItem());
			if (weapon == null || !mob.getSensing().hasLineOfSight(target) || Math.abs(target.getY() - mob.getY()) > (weapon.isRanged() ? 12 : 2)) {
				return null;
			}
			double far = mob.distanceTo(target);
			List<Move> can = movesOf(mob).stream().filter(move -> move.fits(weapon) && far <= Techniques.range(move, weapon) && (far > 2.2 || move != Move.HOOK && move.sign() != Sign.AIM)).toList();
			// Two signs at once are too much for anybody.
			if (can.isEmpty() || mob.level().getEntitiesOfClass(Mob.class, target.getBoundingBox().inflate(CROWD), Foes::isWindingUp).size() > 0) {
				return null;
			}
			return can.get(mob.getRandom().nextInt(can.size()));
		}

		@Override
		public void start() {
			LivingEntity target = mob.getTarget();
			Move move = target == null ? null : pick(target);
			next = mob.level().getGameTime() + PAUSE + mob.getRandom().nextInt(MORE);
			if (move != null) {
				mob.stopUsingItem();
				double strong = TAUGHT.containsKey(mob) ? 1 : switch (strength((ServerLevel) mob.level())) {
					case LOW -> 0.75;
					case USUAL -> 1;
					case HIGH -> 1.25;
				};
				begin(mob, target, move, Fighting.weaponOf(mob.getMainHandItem()), strong);
			}
		}

		@Override
		public boolean canContinueToUse() {
			return isWindingUp(mob) || Techniques.isBusy(mob);
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			go(mob);
		}

		@Override
		public void stop() {
			WINDING.remove(mob);
		}
	}
}
