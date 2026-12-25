package io.github.gwmandrona.dfworlds.husbandry;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.FollowLeaderGoal;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;

/** How a trained animal behaves, on top of what its body does by itself. */
public final class Obedience {
	private static final double WALK = 1.1;
	private static final double RUN = 1.4;
	/** How far from its owner it fights. */
	private static final double LEASH = 20;
	private static final int RECENT_TICKS = 200;

	private Obedience() {
	}

	static void addGoals(PathfinderMob mob) {
		GoalSelector goals = ((MobAccessor) mob).dfworlds$goals();
		if (goals.getAvailableGoals().stream().anyMatch(wrapped -> wrapped.getGoal() instanceof Wait)) {
			return;
		}
		goals.addGoal(0, new Wait(mob));
		goals.addGoal(2, new Heel(mob));
		goals.addGoal(3, new MoveTowardsRestrictionGoal(mob, 1));
		((MobAccessor) mob).dfworlds$targets().addGoal(0, new NearestAttackableTargetGoal<>(mob, Mob.class, 5, true, false, (target, level) -> defends(mob, target)) {
			@Override
			public boolean canUse() {
				return fights(mob) && super.canUse();
			}

			@Override
			public boolean canContinueToUse() {
				return fights(mob) && super.canContinueToUse();
			}
		});
	}

	private static boolean fights(Mob mob) {
		Training training = Animals.trainingOf(mob);
		return training != null && training.war();
	}

	/** Whom it never hurts, whatever happens. */
	static boolean isFriend(Mob animal, LivingEntity other) {
		if (other instanceof Player || Companions.isTravelling(other)) {
			return true;
		}
		return Animals.isTrained(other) || other instanceof TamableAnimal pet && pet.isTame() || other instanceof AbstractVillager;
	}

	/** True for whoever attacks it or its owner, and for whatever its owner attacks. */
	static boolean defends(Mob animal, LivingEntity target) {
		if (isFriend(animal, target) || target instanceof Creeper) {
			return false;
		}
		ServerPlayer owner = Animals.ownerOf(animal);
		LivingEntity middle = owner == null || Animals.trainingOf(animal).order() != Training.Order.FOLLOW ? animal : owner;
		if (middle.distanceTo(target) > LEASH) {
			return false;
		}
		LivingEntity prey = target instanceof Mob mob ? mob.getTarget() : null;
		return prey == animal || prey != null && (prey == owner || owner != null && Companions.leaderOf(prey) == owner)
			|| owner != null && (owner.getLastHurtByMob() == target
				|| owner.getLastHurtMob() == target && owner.tickCount - owner.getLastHurtMobTimestamp() < RECENT_TICKS);
	}

	/** True if a trained animal has no reason to attack this one. Wild ones never spare anyone here. */
	public static boolean spares(LivingEntity animal, LivingEntity target) {
		if (!(animal instanceof Mob mob) || !Animals.isTrained(mob) || Animals.isHound(mob)) {
			return false;
		}
		return isFriend(mob, target) || mob.getLastHurtByMob() != target && !(fights(mob) && defends(mob, target));
	}

	/** Stands where it was told to wait, until it has to fight. */
	private static final class Wait extends Goal {
		private final PathfinderMob mob;

		private Wait(PathfinderMob mob) {
			this.mob = mob;
			setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			Training training = Animals.trainingOf(mob);
			return training != null && training.order() == Training.Order.STAY && mob.getTarget() == null;
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void start() {
			mob.getNavigation().stop();
		}

		@Override
		public void tick() {
			mob.getNavigation().stop();
			mob.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		}
	}

	private static final class Heel extends FollowLeaderGoal {
		private final PathfinderMob mob;

		private Heel(PathfinderMob mob) {
			super(mob, () -> leader(mob), WALK, RUN);
			this.mob = mob;
		}

		private static ServerPlayer leader(PathfinderMob mob) {
			Training training = Animals.trainingOf(mob);
			ServerPlayer owner = training == null || training.order() != Training.Order.FOLLOW ? null : Animals.ownerOf(mob);
			if (owner == null || mob.isVehicle() || swims(mob) && !owner.isInWater()) {
				return null;
			}
			if (mob.getTarget() != null) {
				if (mob.distanceTo(owner) < LEASH + 4) {
					return null;
				}
				mob.setTarget(null);
			}
			return owner;
		}

		private static boolean swims(PathfinderMob mob) {
			Species species = Animals.speciesOf(mob);
			return species != null && species.swims();
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void tick() {
			// Some bodies have a mind of their own about where to go.
			mob.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
			if (mob instanceof Camel camel && camel.isCamelSitting()) {
				camel.standUp();
			}
			super.tick();
		}

		@Override
		protected boolean canStand(BlockPos spot) {
			return swims(mob) ? mob.level().isWaterAt(spot) : super.canStand(spot);
		}
	}
}
