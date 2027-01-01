package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import io.github.gwmandrona.dfworlds.husbandry.Cavalry;
import io.github.gwmandrona.dfworlds.wilds.Game;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

/** Adds Dwarf Fortress behavior to vanilla mobs as they load. */
final class MobBehavior {
	private static final double SQUAD_RANGE = 32;
	private static final double GROUP_RANGE = 10;
	/** A squad forgets its losses after two minutes without another. */
	private static final int LOSSES_FADE_AFTER = 2400;

	private record Losses(int count, long lastAt) {
	}

	/** Squadmates each mob has seen die lately. Not saved: a reloaded squad starts fresh. */
	private static final Map<Mob, Losses> LOSSES = new WeakHashMap<>();

	private MobBehavior() {
	}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof PathfinderMob mob && CreatureModule.isDfLevel(level)) {
				addGoals(mob);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Mob mob && mob.level() instanceof ServerLevel level && CreatureModule.isDfLevel(level)) {
				rememberLoss(mob, level);
			}
		});
	}

	private static void addGoals(PathfinderMob mob) {
		// Training may wear off again, so this comes even to those that are trained.
		Role role = mob instanceof TamableAnimal pet && pet.isTame() ? null : MobRoles.wildRoleOf(mob);
		if (role == null || mob.entityTags().contains(NightSpawner.BOGEYMAN_TAG)) {
			return;
		}
		if (Necromancers.isServant(mob)) {
			Necromancers.addGoals(mob, ((MobAccessor) mob).dfworlds$goals(), ((MobAccessor) mob).dfworlds$targets());
			return;
		}
		if (role == Role.CITIZEN || role == Role.GUARD) {
			MobRoles.joinLocalCivilization(mob);
		}
		if (role == Role.GRAZER && mob instanceof Animal animal) {
			Wildlife.addGoals(animal);
		}
		MobAccessor access = (MobAccessor) mob;
		if (mob.entityTags().contains(NamedCreatures.WATCH_TAG)) {
			// Guards go from post to post, and stand still there.
			access.dfworlds$goals().removeAllGoals(goal -> goal instanceof RandomStrollGoal);
		}
		if (role == Role.GOBLIN || role == Role.BANDIT || role == Role.SOLDIER) {
			access.dfworlds$goals().addGoal(0, new WaitAfterSurrenderGoal(mob));
			access.dfworlds$goals().addGoal(1, new FleeLostFightGoal(mob));
		}
		if (role == Role.WAR_ANIMAL) {
			access.dfworlds$goals().addGoal(1, new FleeLostFightGoal(mob));
		}
		if (role == Role.TRIBESMAN) {
			access.dfworlds$goals().addGoal(1, new FleeLostFightGoal(mob));
			CavernBodies.addTribeGoals(mob);
		}
		if (role == Role.KOBOLD) {
			access.dfworlds$goals().addGoal(1, new StealAndRunGoal(mob));
		}
		// Citizens and grazers have no attack of their own, so a target would do nothing for them.
		if (role.isGoblinSide() || role == Role.BANDIT || role == Role.SOLDIER || role == Role.GUARD || role == Role.WAR_ANIMAL || role == Role.UNDEAD
				|| role == Role.BEAST || role == Role.PREDATOR) {
			access.dfworlds$goals().addGoal(4, new MarchGoal(mob));
			access.dfworlds$targets().addGoal(3, new NearestAttackableTargetGoal<>(mob, LivingEntity.class, 10, true, false,
				(target, level) -> target != mob && !hasLostNerve(mob) && MobRoles.areEnemies(mob, target)));
		}
		if (role == Role.GUARD || role == Role.SOLDIER || role == Role.WAR_ANIMAL || role.isGoblinSide()) {
			// Illagers hate everyone by nature, but the animals of goblins only have a wolf's body.
			boolean hates = role.isGoblinSide() && !(mob instanceof Enemy);
			access.dfworlds$targets().addGoal(2, new NearestAttackableTargetGoal<>(mob, Player.class, 10, true, false,
				(target, level) -> target instanceof ServerPlayer player && !hasLostNerve(mob) && (hates || Standing.isEnemy(player, MobRoles.civilizationOf(mob))
					|| Soldiers.isFoe(player, MobRoles.civilizationOf(mob)))));
		}
		if (role == Role.BEAST) {
			Megabeasts.load(mob);
			access.dfworlds$targets().addGoal(3, new NearestAttackableTargetGoal<>(mob, Player.class, true));
		}
		if (role == Role.PREDATOR) {
			access.dfworlds$targets().addGoal(4, new NearestAttackableTargetGoal<>(mob, LivingEntity.class, 20, true, false,
				(target, level) -> isPerson(target) && willHunt(mob, target, level)));
		}
	}

	private static boolean isPerson(LivingEntity entity) {
		return entity instanceof Player || MobRoles.of(entity) == Role.CITIZEN;
	}

	private static boolean willHunt(Mob hunter, LivingEntity person, ServerLevel level) {
		if (MobRoles.of(hunter) != Role.PREDATOR || hunter.isBaby()) {
			return false;
		}
		int pack = hunter.level().getEntitiesOfClass(Mob.class, hunter.getBoundingBox().inflate(GROUP_RANGE),
			other -> other.isAlive() && other.getType() == hunter.getType() && MobRoles.of(other) == Role.PREDATOR).size();
		int group = person.level().getEntitiesOfClass(LivingEntity.class, person.getBoundingBox().inflate(GROUP_RANGE),
			other -> other.isAlive() && isPerson(other)).size();
		return Hunting.willAttackPerson(pack, group, person.getHealth() / person.getMaxHealth(),
			Wildlife.isAgitated(level, person.blockPosition()) || Game.isHungry(level, person.blockPosition()));
	}

	static boolean hasLostNerve(Mob mob) {
		Role role = MobRoles.of(mob);
		if (role == Role.WAR_ANIMAL) {
			return Cavalry.isAbandoned(mob);
		}
		if (role == null || !role.losesNerve()) {
			return false;
		}
		int alive = squadOf(mob).size() + 1;
		Losses losses = LOSSES.get(mob);
		boolean recent = losses != null && mob.level().getGameTime() - losses.lastAt() < LOSSES_FADE_AFTER;
		int startingSize = alive + (recent ? losses.count() : 0);
		return Morale.shouldFlee(role, startingSize, alive, mob.getHealth() / mob.getMaxHealth());
	}

	static boolean wantsToSurrender(Mob mob) {
		Role role = MobRoles.of(mob);
		return role != null && Morale.shouldSurrender(role, squadOf(mob).size() + 1, mob.getHealth() / mob.getMaxHealth());
	}

	private static void rememberLoss(Mob fallen, ServerLevel level) {
		if (MobRoles.of(fallen) == null) {
			return;
		}
		long now = level.getGameTime();
		for (Mob witness : squadOf(fallen)) {
			LOSSES.merge(witness, new Losses(1, now), (old, added) ->
				new Losses(now - old.lastAt() < LOSSES_FADE_AFTER ? old.count() + 1 : 1, now));
		}
	}

	/** Living squadmates nearby from the same civilization, without the mob itself. Goblins and their trolls fight as one squad. */
	private static List<Mob> squadOf(Mob mob) {
		Role role = MobRoles.of(mob);
		return mob.level().getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(SQUAD_RANGE), other -> {
			Role otherRole = MobRoles.of(other);
			return other != mob && other.isAlive() && otherRole != null
				&& (otherRole == role || otherRole.isGoblinSide() && role.isGoblinSide())
				&& MobRoles.civilizationOf(other) == MobRoles.civilizationOf(mob);
		});
	}
}
