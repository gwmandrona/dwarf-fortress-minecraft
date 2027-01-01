package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Dread;
import io.github.gwmandrona.dfworlds.creature.Guards;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.Vec3;

/**
 * What townspeople do when danger comes, instead of the panic of Minecraft's villagers. They stop and look. Then the brave
 * stand their ground, some run for a guard, and the others go indoors and stay there until it is over. {@link Fright} decides
 * who does what.
 */
public final class Alarm {
	private static final int STARTLED = 14, CALM = 200, LOOK = 10;
	private static final double SEEN = 24, HEARD = 8, TOO_CLOSE = 5, REACH = 2.4, GUARD_RANGE = 40, AT_GUARD = 7, PARENT_RANGE = 32;
	private static final float RUN = 0.75F;
	/** What a blow from somebody's fists or tools does, and the ticks between two of them. */
	private static final float BLOW = 2;
	private static final int PAUSE = 25;
	private static final double EARSHOT = 20;

	private static final class Scare {
		/** Null for a raid that they have not seen yet. */
		LivingEntity foe;
		final long since;
		long seen;
		Fright way;
		Outing refuge;
		Mob guard;
		Villager parent;
		long struck;

		Scare(LivingEntity foe, long now) {
			this.foe = foe;
			since = now;
			seen = now;
		}
	}

	private static final Map<Villager, Scare> SCARES = new WeakHashMap<>();

	private Alarm() {}

	/** True while someone fears for their life, or for somebody else's. */
	public static boolean isAlarmed(Mob mob) { return mob instanceof Villager && SCARES.containsKey(mob); }

	/** What they do about it, or null for those who are calm or have only just seen it. */
	public static Fright wayOf(Mob mob) {
		Scare scare = mob instanceof Villager ? SCARES.get(mob) : null;
		return scare == null ? null : scare.way;
	}

	/** True for those whose fear is decided here, and not by Minecraft. */
	public static boolean covers(Villager villager) {
		return villager.level() instanceof ServerLevel level && CreatureModule.isDfLevel(level);
	}

	/** They saw this one do something terrible. */
	static void frighten(Villager villager, LivingEntity foe) {
		if (isOpen(villager) && !SCARES.containsKey(villager)) begin(villager, foe);
	}

	private static boolean isOpen(Villager villager) {
		return covers(villager) && villager.isAlive() && !villager.isNoAi() && !Companions.isTravelling(villager) && !Guards.isGuard(villager) && !villager.entityTags().contains(MobRoles.HELD_TAG);
	}

	/** Called every tick before a villager moves. True if fear decides where they go now. */
	static boolean guide(Villager villager) {
		Scare scare = SCARES.get(villager);
		if (scare == null) {
			LivingEntity foe = foeOf(villager);
			if (foe == null && !(villager.tickCount % 20 == 0 && isRaided(villager)) || !isOpen(villager)) return false;
			scare = begin(villager, foe);
		}
		if (!isOpen(villager)) {
			SCARES.remove(villager);
			return false;
		}
		ServerLevel level = (ServerLevel) villager.level();
		long now = level.getGameTime();
		if ((villager.tickCount & 7) == 0) {
			LivingEntity nearest = foeOf(villager);
			if (nearest != null) scare.foe = nearest;
			if (scare.foe != null && (!scare.foe.isAlive() || scare.foe.level() != level || !(scare.foe instanceof ServerPlayer) && !Dread.isThreat(villager, scare.foe))) scare.foe = null;
			double far = scare.foe == null ? Double.MAX_VALUE : scare.foe.distanceTo(villager);
			if (far < HEARD || far < SEEN && villager.hasLineOfSight(scare.foe) || StoryModule.isRaided(level)) scare.seen = now;
			if (now - scare.seen > CALM) {
				SCARES.remove(villager);
				halt(villager);
				if (level.getRandom().nextInt(3) == 0) Routines.remark(level, villager, Greeting.relief(Pastimes.natureOf(story(level), villager), level.getRandom().nextInt(64)), EARSHOT, false);
				return false;
			}
		}
		if (now - scare.since < STARTLED) {
			halt(villager);
			face(villager, scare.foe);
			return true;
		}
		if (scare.way == null) decide(level, villager, scare);
		act(level, villager, scare, now);
		return true;
	}

	private static StoryLevel story(ServerLevel level) { return StoryModule.storyOf(level).orElse(null); }

	private static boolean isRaided(Villager villager) {
		ServerLevel level = (ServerLevel) villager.level();
		return StoryModule.isRaided(level) && StoryModule.isUnderAttack(level, villager.blockPosition());
	}

	/** Whoever hurt them, or the nearest of those to fear. */
	private static LivingEntity foeOf(Villager villager) {
		LivingEntity hurt = villager.getBrain().getMemory(MemoryModuleType.HURT_BY_ENTITY).filter(LivingEntity::isAlive).orElse(null);
		if (hurt != null && (!(hurt instanceof ServerPlayer player) || !player.isCreative())) return hurt;
		return villager.getBrain().getMemory(MemoryModuleType.NEAREST_HOSTILE).filter(LivingEntity::isAlive).orElse(null);
	}

	private static Scare begin(Villager villager, LivingEntity foe) {
		ServerLevel level = (ServerLevel) villager.level();
		Scare scare = new Scare(foe, level.getGameTime());
		SCARES.put(villager, scare);
		Routines.forget(villager);
		if (villager.isSleeping()) villager.stopSleeping();
		if (foe != null) {
			Routines.sound(level, villager, SoundEvents.VILLAGER_NO, 1);
			level.sendParticles(ParticleTypes.SPLASH, villager.getX(), villager.getEyeY() + 0.3, villager.getZ(), 5, 0.25, 0.1, 0.25, 0);
		}
		return scare;
	}

	private static void decide(ServerLevel level, Villager villager, Scare scare) {
		StoryLevel story = story(level);
		List<Mob> around = level.getEntitiesOfClass(Mob.class, villager.getBoundingBox().inflate(GUARD_RANGE, 16, GUARD_RANGE), Mob::isAlive);
		int civ = MobRoles.civilizationOf(villager);
		scare.guard = scare.foe == null ? null : around.stream().filter(m -> (MobRoles.of(m) == Role.GUARD || MobRoles.of(m) == Role.SOLDIER || m instanceof Villager v && Guards.isGuard(v)) && MobRoles.civilizationOf(m) == civ)
			.min(Comparator.comparingDouble(villager::distanceToSqr)).orElse(null);
		if (villager.isBaby() && story != null) {
			HistoricalFigure child = story.world().figure(NamedCreatures.figureId(villager));
			Set<Integer> parents = child == null ? Set.of() : Kin.parents(story.world(), child).stream().map(HistoricalFigure::id).collect(Collectors.toSet());
			scare.parent = (Villager) around.stream().filter(m -> m instanceof Villager v && !v.isBaby() && v.distanceTo(villager) < PARENT_RANGE && parents.contains(NamedCreatures.figureId(v))).findFirst().orElse(null);
		}
		int foes = (int) around.stream().filter(m -> m.distanceTo(villager) < SEEN && Dread.isThreat(villager, m)).count();
		boolean unbeatable = scare.foe == null || scare.foe instanceof ServerPlayer || Dread.isMonstrous(scare.foe);
		scare.way = Fright.of(Pastimes.natureOf(story, villager), villager.isBaby(), villager.getHealth() / villager.getMaxHealth(), unbeatable, foes, scare.guard != null, scare.parent != null);
		if (scare.foe == null || level.getRandom().nextInt(3) > 0) return;
		String name = scare.foe instanceof ServerPlayer || scare.foe.hasCustomName() && scare.foe.getCustomName().getString().length() > 14 ? null : scare.foe.getName().getString().toLowerCase(java.util.Locale.ROOT);
		Routines.remark(level, villager, Greeting.alarm(scare.way, name, level.getRandom().nextInt(64)), EARSHOT, false);
	}

	private static void act(ServerLevel level, Villager villager, Scare scare, long now) {
		switch (scare.way) {
			case STAND -> {
				if (scare.foe == null) {
					halt(villager);
					return;
				}
				if (villager.getHealth() < villager.getMaxHealth() * Fright.GIVES_UP) {
					scare.way = Fright.HIDE;
					return;
				}
				halt(villager);
				face(villager, scare.foe);
				if (now - scare.struck >= PAUSE && villager.distanceTo(scare.foe) <= REACH && villager.hasLineOfSight(scare.foe)) {
					scare.struck = now;
					villager.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, true);
					scare.foe.hurtServer(level, level.damageSources().mobAttack(villager), BLOW);
				}
			}
			case CALL -> {
				if (scare.guard == null || !scare.guard.isAlive() || scare.foe == null || scare.foe.distanceTo(villager) < TOO_CLOSE || now - scare.since > CALM * 2) {
					scare.way = Fright.HIDE;
				} else if (scare.guard.distanceTo(villager) < AT_GUARD) {
					if (scare.guard.getTarget() == null && MobRoles.areEnemies(scare.guard, scare.foe) && scare.guard.canAttack(scare.foe)) scare.guard.setTarget(scare.foe);
					scare.way = Fright.HIDE;
				} else {
					run(villager, scare.guard.position(), 4);
				}
			}
			case PARENT -> {
				if (scare.parent == null || !scare.parent.isAlive() || scare.parent.distanceTo(villager) > PARENT_RANGE * 1.5) scare.way = Fright.HIDE;
				else if (scare.parent.distanceTo(villager) > 2) run(villager, scare.parent.position(), 1);
				else halt(villager);
			}
			case HIDE -> hide(level, villager, scare, now);
		}
	}

	private static void hide(ServerLevel level, Villager villager, Scare scare, long now) {
		boolean safe = scare.refuge != null && scare.refuge.entered;
		if (scare.foe != null && !safe && scare.foe.distanceTo(villager) < TOO_CLOSE && !isBetween(villager, scare)) {
			// Away from it first. The way to the door can wait.
			if (villager.tickCount % LOOK == 0) {
				Vec3 away = DefaultRandomPos.getPosAway(villager, 12, 6, scare.foe.position());
				if (away != null) run(villager, away, 0);
			}
			return;
		}
		if (scare.refuge == null || !safe && now > scare.refuge.giveUp) {
			if (scare.refuge == null && villager.tickCount % LOOK != 0) return;
			scare.refuge = Pastimes.refuge(level, villager, scare.foe == null ? null : scare.foe.position(), now + CALM * 2);
			if (scare.refuge == null) {
				if (scare.foe == null) {
					halt(villager);
				} else if (villager.getNavigation().isDone()) {
					Vec3 away = DefaultRandomPos.getPosAway(villager, 12, 6, scare.foe.position());
					if (away != null) run(villager, away, 0);
				}
				return;
			}
			scare.refuge.speed = RUN;
		}
		Routines.walk(villager, scare.refuge);
		// Whoever has made it looks to the door.
		if (scare.refuge.since >= 0) villager.getLookControl().setLookAt(scare.refuge.door.x, scare.refuge.door.y + 1.5, scare.refuge.door.z, 10, 30);
	}

	/** True if the way to the door leads away from what they fear. */
	private static boolean isBetween(Villager villager, Scare scare) {
		if (scare.refuge == null) return false;
		Vec3 way = scare.refuge.door.subtract(villager.position()), foe = scare.foe.position().subtract(villager.position());
		return way.dot(foe) < 0 || way.length() < 3;
	}

	private static void run(Villager villager, Vec3 to, int near) {
		WalkTarget now = villager.getBrain().getMemory(MemoryModuleType.WALK_TARGET).orElse(null);
		if (now == null || now.getTarget().currentPosition().distanceToSqr(to) > 4) villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(to, RUN, near));
	}

	private static void halt(Villager villager) {
		villager.getNavigation().stop();
		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		villager.getMoveControl().setWantedPosition(villager.getX(), villager.getY(), villager.getZ(), 0);
	}

	private static void face(Villager villager, LivingEntity foe) {
		if (foe != null) villager.getLookControl().setLookAt(foe, 30, 30);
	}
}
