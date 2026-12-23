package io.github.gwmandrona.dfworlds.creature;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** What companions do instead of a villager's daily routine. A villager's base speed is high, so these multiply it by less than 1. */
final class CompanionGoals {
	private static final double WALK = 0.6;
	private static final double RUN = 0.75;
	/** Below this share of its health a companion stops fighting and stays close. */
	private static final double RETREAT_HEALTH = 0.3;
	/** How far from the leader, or from where it was told to wait, an enemy may be. */
	private static final double GUARD_RANGE = 16;
	private static final int RECENT_TICKS = 200;

	private CompanionGoals() {
	}

	static void addTo(Villager villager, GoalSelector goals, GoalSelector targets) {
		goals.addGoal(0, new FloatGoal(villager) {
			@Override
			public boolean canUse() {
				return Companions.isTravelling(villager) && super.canUse();
			}
		});
		goals.addGoal(1, new OpenDoorGoal(villager, true) {
			@Override
			public boolean canUse() {
				return Companions.isTravelling(villager) && super.canUse();
			}
		});
		goals.addGoal(1, new Travel(villager));
		goals.addGoal(2, new AvoidEntityGoal<>(villager, Creeper.class, 6, WALK, RUN) {
			@Override
			public boolean canUse() {
				return Companions.isTravelling(villager) && super.canUse();
			}
		});
		goals.addGoal(3, new ShootGoal(villager, RUN) {
			@Override
			public boolean canUse() {
				return Companions.isTravelling(villager) && canFight(villager) && super.canUse();
			}
		});
		goals.addGoal(3, new MeleeAttackGoal(villager, RUN, true) {
			@Override
			public boolean canUse() {
				return Companions.isTravelling(villager) && canFight(villager) && !ShootGoal.isShooter(villager) && super.canUse();
			}

			@Override
			public boolean canContinueToUse() {
				return Companions.isTravelling(villager) && canFight(villager) && !ShootGoal.isShooter(villager) && super.canContinueToUse();
			}
		});
		goals.addGoal(4, new Follow(villager));
		targets.addGoal(1, new NearestAttackableTargetGoal<>(villager, Mob.class, 5, true, false,
				(target, level) -> shouldFight(villager, target)) {
			@Override
			public boolean canUse() {
				return Companions.isTravelling(villager) && canFight(villager) && super.canUse();
			}

			@Override
			public boolean canContinueToUse() {
				return Companions.isTravelling(villager) && canFight(villager)
					&& isInReach(villager, villager.getTarget()) && super.canContinueToUse();
			}
		});
	}

	private static boolean canFight(Villager villager) {
		return villager.getHealth() > villager.getMaxHealth() * RETREAT_HEALTH;
	}

	/** Companions defend their leader and themselves, help with whatever the leader attacks, and attack their people's enemies. */
	private static boolean shouldFight(Villager companion, LivingEntity target) {
		// Hitting a creeper with a sword gets everyone blown up. Shooting it does not.
		if (target instanceof Creeper && !ShootGoal.isShooter(companion) || Companions.isTravelling(target) || !isInReach(companion, target)) {
			return false;
		}
		if (target instanceof Mob mob && mob.getTarget() == companion || MobRoles.areEnemies(companion, target)) {
			return true;
		}
		ServerPlayer leader = Companions.leaderOf(companion);
		if (leader == null) {
			return false;
		}
		return target instanceof Mob mob && mob.getTarget() == leader
			|| leader.getLastHurtByMob() == target
			|| leader.getLastHurtMob() == target && leader.tickCount - leader.getLastHurtMobTimestamp() < RECENT_TICKS;
	}

	private static boolean isInReach(Villager companion, LivingEntity target) {
		if (target == null) {
			return false;
		}
		ServerPlayer leader = Companions.leaderOf(companion);
		LivingEntity center = leader == null || Companions.isWaiting(companion) ? companion : leader;
		return center.distanceTo(target) < GUARD_RANGE;
	}

	/** Heals between fights, leaves a leader who became an enemy, and goes home after parting. Uses no flags, so it runs beside the rest. */
	static final class Travel extends Goal {
		private static final int CHECK_TICKS = 100;
		private static final double IN_SIGHT = 32;

		private final Villager villager;
		private long nextCheck;

		Travel(Villager villager) {
			this.villager = villager;
			setFlags(EnumSet.noneOf(Flag.class));
		}

		@Override
		public boolean canUse() {
			return (Companions.isTravelling(villager) || villager.hasAttached(Companions.GOING_HOME))
				&& villager.level().getGameTime() >= nextCheck;
		}

		@Override
		public boolean canContinueToUse() {
			return false;
		}

		@Override
		public void start() {
			nextCheck = villager.level().getGameTime() + CHECK_TICKS;
			if (villager.hasAttached(Companions.GOING_HOME)) {
				goHome();
				return;
			}
			ServerPlayer leader = Companions.leaderOf(villager);
			if (leader != null && Standing.isEnemy(leader, MobRoles.civilizationOf(villager))) {
				leader.sendSystemMessage(Component.literal(
					villager.getName().getString() + " will not follow an enemy of their people, and leaves you."));
				Companions.part(villager);
			} else if (villager.getTarget() == null) {
				villager.heal(1);
			}
		}

		private void goHome() {
			BlockPos home = villager.getAttached(Companions.GOING_HOME);
			ServerLevel level = (ServerLevel) villager.level();
			if (home.closerThan(villager.blockPosition(), IN_SIGHT)) {
				villager.removeAttached(Companions.GOING_HOME);
			} else if (level.getNearestPlayer(villager, IN_SIGHT) == null) {
				villager.removeAttached(Companions.GOING_HOME);
				// Loads the place first, so the villager is saved there.
				level.getChunk(home);
				villager.teleportTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5);
			}
		}
	}

	/** Keeps near the leader, and catches up like a tamed wolf when left behind. */
	private static final class Follow extends Goal {
		private static final double START = 6;
		private static final double STOP = 3;
		private static final double HURRY = 10;
		private static final double CATCH_UP = 20;

		private final Villager villager;
		private ServerPlayer leader;
		private int nextPath;

		Follow(Villager villager) {
			this.villager = villager;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			leader = follows();
			return leader != null && villager.distanceTo(leader) > START;
		}

		@Override
		public boolean canContinueToUse() {
			leader = follows();
			return leader != null && villager.distanceTo(leader) > STOP;
		}

		private ServerPlayer follows() {
			ServerPlayer player = Companions.isWaiting(villager) ? null : Companions.leaderOf(villager);
			return player == null || player.isSpectator() ? null : player;
		}

		@Override
		public void start() {
			nextPath = 0;
		}

		@Override
		public void stop() {
			villager.getNavigation().stop();
		}

		@Override
		public void tick() {
			villager.getLookControl().setLookAt(leader, 10, villager.getMaxHeadXRot());
			if (--nextPath > 0) {
				return;
			}
			nextPath = adjustedTickDelay(10);
			double distance = villager.distanceTo(leader);
			if (distance > CATCH_UP && catchUp(leader)) {
				return;
			}
			villager.getNavigation().moveTo(leader, distance > HURRY ? RUN : WALK);
		}

		private boolean catchUp(Player leader) {
			for (int attempt = 0; attempt < 10; attempt++) {
				int x = villager.getRandom().nextInt(7) - 3;
				int z = villager.getRandom().nextInt(7) - 3;
				if (Math.max(Math.abs(x), Math.abs(z)) < 2) {
					continue;
				}
				for (int y = -1; y <= 1; y++) {
					BlockPos spot = leader.blockPosition().offset(x, y, z);
					if (canStand(spot)) {
						villager.getNavigation().stop();
						villager.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, villager.getYRot(), villager.getXRot());
						return true;
					}
				}
			}
			return false;
		}

		private boolean canStand(BlockPos spot) {
			return WalkNodeEvaluator.getPathTypeStatic(villager, spot) == PathType.WALKABLE
				&& villager.level().noCollision(villager, villager.getBoundingBox().move(spot.subtract(villager.blockPosition())));
		}
	}
}
