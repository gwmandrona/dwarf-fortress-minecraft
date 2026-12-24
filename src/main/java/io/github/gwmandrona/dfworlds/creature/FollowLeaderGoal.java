package io.github.gwmandrona.dfworlds.creature;

import java.util.EnumSet;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/** Keeps near the leader, and catches up like a tamed wolf when left behind. */
final class FollowLeaderGoal extends Goal {
	private static final double START = 6;
	private static final double STOP = 3;
	private static final double HURRY = 10;
	private static final double CATCH_UP = 20;

	private final PathfinderMob mob;
	private final Supplier<ServerPlayer> whom;
	private final double walk;
	private final double run;
	private ServerPlayer leader;
	private int nextPath;

	/** @param whom the leader, or null while there is nobody to follow */
	FollowLeaderGoal(PathfinderMob mob, Supplier<ServerPlayer> whom, double walk, double run) {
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

	private ServerPlayer follows() {
		ServerPlayer player = whom.get();
		return player == null || player.isSpectator() ? null : player;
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

	private boolean catchUp(Player leader) {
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

	private boolean canStand(BlockPos spot) {
		return WalkNodeEvaluator.getPathTypeStatic(mob, spot) == PathType.WALKABLE
			&& mob.level().noCollision(mob, mob.getBoundingBox().move(spot.subtract(mob.blockPosition())));
	}
}
