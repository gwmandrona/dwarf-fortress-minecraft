package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

/** Walks to where {@link March} sent the mob, in short stretches, because a path reaches only so far. */
final class MarchGoal extends Goal {
	private static final double ARRIVED = 5;
	private static final double DIRECT_RANGE = 16;
	private static final double SPEED = 1.0, STROLL = 0.55;

	private final PathfinderMob mob;

	MarchGoal(PathfinderMob mob) {
		this.mob = mob;
		setFlags(EnumSet.of(Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		return mob.hasAttached(March.DESTINATION) && mob.getTarget() == null;
	}

	@Override
	public void tick() {
		BlockPos destination = mob.getAttached(March.DESTINATION);
		if (destination == null) {
			return;
		}
		Vec3 goal = Vec3.atBottomCenterOf(destination);
		if (mob.position().distanceTo(goal) < ARRIVED) {
			mob.removeAttached(March.DESTINATION);
			mob.getNavigation().stop();
		} else if (mob.getNavigation().isDone()) {
			Vec3 way = mob.level() instanceof ServerLevel level ? StoryModule.wayTo(level, mob.position(), goal) : goal;
			Vec3 next = mob.position().distanceTo(way) < DIRECT_RANGE ? way
				: DefaultRandomPos.getPosTowards(mob, 14, 7, way, Math.PI / 3);
			if (next != null) {
				mob.getNavigation().moveTo(next.x, next.y, next.z, mob.entityTags().contains(NamedCreatures.WATCH_TAG) ? STROLL : SPEED);
			}
		}
	}

	@Override
	public void stop() {
		mob.getNavigation().stop();
	}
}
