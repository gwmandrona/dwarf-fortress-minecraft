package io.github.gwmandrona.dfworlds.story;

import java.util.EnumSet;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

/** Walks to a place that moves, in short stretches. */
final class Walk extends Goal {
	private final PathfinderMob mob;
	private final Supplier<Vec3> where;
	private final double near, speed;
	private int next;

	/** @param where null while there is nowhere to go */
	Walk(PathfinderMob mob, Supplier<Vec3> where, double near, double speed) {
		this.mob = mob;
		this.where = where;
		this.near = near;
		this.speed = speed;
		setFlags(EnumSet.of(Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		if (mob.getTarget() != null) return false;
		Vec3 goal = where.get();
		return goal != null && goal.distanceTo(mob.position()) > near;
	}

	@Override
	public void start() { next = 0; }

	@Override
	public void tick() {
		if (--next > 0 && !mob.getNavigation().isDone()) return;
		next = 10;
		Vec3 goal = where.get();
		if (goal == null) return;
		if (mob.level() instanceof ServerLevel level) goal = StoryModule.wayTo(level, mob.position(), goal);
		Vec3 step = goal.distanceTo(mob.position()) < 16 ? goal : DefaultRandomPos.getPosTowards(mob, 14, 7, goal, Math.PI / 3);
		if (step != null) mob.getNavigation().moveTo(step.x, step.y, step.z, speed);
	}

	@Override
	public void stop() { mob.getNavigation().stop(); }
}
