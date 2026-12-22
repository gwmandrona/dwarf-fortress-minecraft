package io.github.gwmandrona.dfworlds.creature;

import java.util.EnumSet;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

/** Drops the fight and runs once {@link Morale} says it is lost. */
final class FleeLostFightGoal extends Goal {
	private static final int RUN_TICKS = 200;
	private static final double SPEED = 1.25;

	private final PathfinderMob mob;
	private LivingEntity threat;
	private long runUntil;

	FleeLostFightGoal(PathfinderMob mob) {
		this.mob = mob;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		LivingEntity enemy = mob.getTarget() != null ? mob.getTarget() : mob.getLastHurtByMob();
		if (enemy == null || !enemy.isAlive() || !MobBehavior.hasLostNerve(mob)) {
			return false;
		}
		threat = enemy;
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		return threat.isAlive() && mob.level().getGameTime() < runUntil;
	}

	@Override
	public void start() {
		runUntil = mob.level().getGameTime() + RUN_TICKS;
		mob.setTarget(null);
		mob.setAggressive(false);
		run();
	}

	@Override
	public void tick() {
		mob.setTarget(null);
		if (mob.getNavigation().isDone()) {
			run();
		}
	}

	@Override
	public void stop() {
		threat = null;
		mob.getNavigation().stop();
	}

	private void run() {
		Vec3 away = DefaultRandomPos.getPosAway(mob, 16, 7, threat.position());
		if (away != null) {
			mob.getNavigation().moveTo(away.x, away.y, away.z, SPEED);
		}
	}
}
