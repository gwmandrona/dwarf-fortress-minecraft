package io.github.gwmandrona.dfworlds.creature;

import java.util.EnumSet;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** Keeps near the leader, and catches up like a tamed wolf when left behind. */
public class FollowLeaderGoal extends Goal {
	private static final double START = 6;
	private static final double STOP = 3;
	private static final double HURRY = 10;
	private static final double CATCH_UP = 20;

	private final PathfinderMob mob;
	private final Supplier<? extends LivingEntity> whom;
	private final double walk;
	private final double run;
	private LivingEntity leader;
	private int nextPath;

	/** @param whom the leader, or null while there is nobody to follow */
	public FollowLeaderGoal(PathfinderMob mob, Supplier<? extends LivingEntity> whom, double walk, double run) {
		this.mob = mob;
		this.whom = whom;
		this.walk = walk;
		this.run = run;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		leader = follows();
		return leader != null && mob.distanceTo(leader) > START;
	}

	@Override
	public boolean canContinueToUse() {
		leader = follows();
		return leader != null && mob.distanceTo(leader) > STOP;
	}

	private LivingEntity follows() {
		LivingEntity ahead = whom.get();
		return ahead == null || ahead.isSpectator() ? null : ahead;
	}

	@Override
	public void start() {
		nextPath = 0;
	}

	@Override
	public void stop() {
		mob.getNavigation().stop();
	}

	@Override
	public void tick() {
		mob.getLookControl().setLookAt(leader, 10, mob.getMaxHeadXRot());
		if (--nextPath > 0) {
			return;
		}
		nextPath = adjustedTickDelay(10);
		double distance = mob.distanceTo(leader);
		if (distance > CATCH_UP && catchUp(leader)) {
			return;
		}
		mob.getNavigation().moveTo(leader, distance > HURRY ? run : walk);
	}

	private boolean catchUp(LivingEntity leader) {
		for (int attempt = 0; attempt < 10; attempt++) {
			int x = mob.getRandom().nextInt(7) - 3;
			int z = mob.getRandom().nextInt(7) - 3;
			if (Math.max(Math.abs(x), Math.abs(z)) < 2) {
				continue;
			}
			for (int y = -1; y <= 1; y++) {
				BlockPos spot = leader.blockPosition().offset(x, y, z);
				if (canStand(spot)) {
					mob.getNavigation().stop();
					mob.snapTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, mob.getYRot(), mob.getXRot());
					return true;
				}
			}
		}
		return false;
	}

	protected boolean canStand(BlockPos spot) {
		return WalkNodeEvaluator.getPathTypeStatic(mob, spot) == PathType.WALKABLE
			&& mob.level().noCollision(mob, mob.getBoundingBox().move(spot.subtract(mob.blockPosition())));
	}
}
