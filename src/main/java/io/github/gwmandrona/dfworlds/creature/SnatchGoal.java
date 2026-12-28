package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** A night troll walks up to somebody, picks them up and carries them away. It looks at nobody else until it is hurt badly enough. */
public final class SnatchGoal extends Goal {
	/** How much it takes until it lets go. */
	public static final float LETS_GO = 25;
	private static final double REACH = 1.4, FREEZES = 12, ARMS = 5.5, DIRECT_RANGE = 16, SNEAKS = 0.9, RUNS = 0.95;

	/** Ticks that it stands before someone it cannot get to. */
	private static final int PATIENCE = 60;

	private final PathfinderMob troll;
	private final LivingEntity victim;
	private final BlockPos away;
	private final float healthBefore;
	private boolean carries, over;
	private int standsBefore;

	private SnatchGoal(PathfinderMob troll, LivingEntity victim, BlockPos away) {
		this.troll = troll;
		this.victim = victim;
		this.away = away;
		healthBefore = troll.getHealth();
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
	}

	/** @param away where it takes them */
	public static SnatchGoal send(PathfinderMob troll, LivingEntity victim, BlockPos away) {
		SnatchGoal goal = new SnatchGoal(troll, victim, away);
		troll.getNavigation().setCanOpenDoors(true);
		// Guards do not see it coming, and then they dare not strike while it has someone in its arms.
		troll.addTag(MobRoles.HELD_TAG);
		((MobAccessor) troll).dfworlds$goals().addGoal(0, goal);
		((MobAccessor) troll).dfworlds$goals().addGoal(0, new OpenDoorGoal(troll, false));
		return goal;
	}

	/** True while it has them. */
	public boolean carries() { return carries && !over; }

	/** True once it let go, or there is nobody to carry off any more. */
	public boolean isOver() { return over; }

	@Override
	public boolean canUse() { return !over; }

	@Override
	public boolean isInterruptable() { return false; }

	@Override
	public boolean requiresUpdateEveryTick() { return true; }

	@Override
	public void tick() {
		if (!victim.isAlive() || victim.isRemoved() || carries && victim.getVehicle() != troll || healthBefore - troll.getHealth() >= LETS_GO) {
			letGo();
		} else if (carries) {
			if (troll.getNavigation().isDone()) walk();
		} else if (troll.getBoundingBox().inflate(REACH).intersects(victim.getBoundingBox()) || standsBefore > PATIENCE) {
			grab();
		} else {
			troll.getLookControl().setLookAt(victim);
			// Its arms are long enough for a fence or a window between them.
			standsBefore = troll.distanceTo(victim) < ARMS && troll.hasLineOfSight(victim) ? standsBefore + 1 : 0;
			if (troll.getNavigation().isDone() || troll.tickCount % 20 == 0) sneak();
		}
	}

	/** Straight to them if there is a way, or else a little closer. */
	private void sneak() {
		Path way = troll.getNavigation().createPath(victim, 1);
		if (way != null && way.canReach()) {
			// Nobody runs once it comes straight at them.
			if (troll.distanceTo(victim) < FREEZES && troll.hasLineOfSight(victim)) victim.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 25, 6, false, false));
			troll.getNavigation().moveTo(way, SNEAKS);
		} else if (troll.getNavigation().isDone()) {
			Vec3 next = DefaultRandomPos.getPosTowards(troll, 12, 5, victim.position(), Math.PI / 2);
			if (next != null) troll.getNavigation().moveTo(next.x, next.y, next.z, SNEAKS);
		}
	}

	/** Pulls them into its arms, wherever they are. */
	public void grab() {
		if (victim.isSleeping()) victim.stopSleeping();
		if (victim instanceof Mob mob) mob.getNavigation().stop();
		if (!victim.startRiding(troll, true, true)) {
			letGo();
			return;
		}
		carries = true;
		victim.addTag(MobRoles.HELD_TAG);
		victim.playSound(SoundEvents.VILLAGER_HURT, 1.5F, 1.1F);
		troll.getNavigation().stop();
	}

	private void walk() {
		Vec3 goal = Vec3.atBottomCenterOf(away);
		Vec3 way = troll.level() instanceof ServerLevel level ? StoryModule.wayTo(level, troll.position(), goal) : goal;
		Vec3 next = troll.position().distanceTo(way) < DIRECT_RANGE ? way : DefaultRandomPos.getPosTowards(troll, 14, 7, way, Math.PI / 3);
		if (next == null || troll.getNavigation().createPath(next.x, next.y, next.z, 1) == null) next = DefaultRandomPos.getPosTowards(troll, 8, 4, way, Math.PI);
		if (next != null) troll.getNavigation().moveTo(next.x, next.y, next.z, RUNS);
	}

	/** Whoever it carries is free again. */
	public void letGo() {
		over = true;
		if (victim.getVehicle() == troll) victim.stopRiding();
		victim.removeTag(MobRoles.HELD_TAG);
		troll.removeTag(MobRoles.HELD_TAG);
		troll.getNavigation().stop();
	}
}
