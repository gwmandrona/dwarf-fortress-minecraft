package io.github.gwmandrona.dfworlds.creature;

import java.util.EnumSet;
import java.util.function.Consumer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

/**
 * Breathes fire or poison at its target. It smokes for a moment first, and the stream turns slowly, so running sideways,
 * hiding behind a wall or raising a shield helps. It never sets blocks on fire, or one dragon would burn down a town.
 */
final class BreathGoal extends Goal {
	private static final double NEAREST = 3;
	private static final double FARTHEST = 11;
	private static final int WARNING_TICKS = 20;
	private static final int TOTAL_TICKS = 60;
	private static final int REST_TICKS = 160;
	private static final int HIT_TICKS = 10;
	private static final float DAMAGE = 4;
	/** Share of the way the stream turns toward its target each tick. */
	private static final double TURN = 0.08;
	/** Cosine of half the stream's angle, about 15 degrees. */
	private static final double WIDTH = 0.966;

	private final PathfinderMob beast;
	private final ParticleOptions stream;
	private final Consumer<LivingEntity> harm;
	private Vec3 aim;
	private int age;
	private long restUntil;

	static BreathGoal ofFire(PathfinderMob beast) {
		return new BreathGoal(beast, ParticleTypes.FLAME, victim -> victim.igniteForSeconds(4));
	}

	/** @param harm what it does to whoever it hits, on top of the damage */
	BreathGoal(PathfinderMob beast, ParticleOptions stream, Consumer<LivingEntity> harm) {
		this.beast = beast;
		this.stream = stream;
		this.harm = harm;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		LivingEntity target = beast.getTarget();
		if (target == null || beast.level().getGameTime() < restUntil) {
			return false;
		}
		double distance = beast.distanceTo(target);
		return distance > NEAREST && distance < FARTHEST && beast.hasLineOfSight(target);
	}

	@Override
	public boolean canContinueToUse() {
		return age < TOTAL_TICKS && beast.getTarget() != null;
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void start() {
		age = 0;
		aim = toTarget(beast.getTarget());
		beast.getNavigation().stop();
		if (beast instanceof Behemoth behemoth) {
			behemoth.rear(TOTAL_TICKS);
		}
		beast.playSound(SoundEvents.ENDER_DRAGON_GROWL, 1.5F, 1.2F);
	}

	@Override
	public void stop() {
		restUntil = beast.level().getGameTime() + REST_TICKS;
	}

	@Override
	public void tick() {
		LivingEntity target = beast.getTarget();
		if (target == null || !(beast.level() instanceof ServerLevel level)) {
			return;
		}
		age++;
		beast.getLookControl().setLookAt(target);
		aim = aim.lerp(toTarget(target), TURN).normalize();
		Vec3 mouth = beast.getEyePosition().add(aim.scale(beast.getBbWidth() / 2));
		if (age < WARNING_TICKS) {
			level.sendParticles(ParticleTypes.LARGE_SMOKE, mouth.x, mouth.y, mouth.z, 3, 0.2, 0.2, 0.2, 0.01);
			return;
		}
		for (double reach = 0; reach < FARTHEST; reach += 1) {
			Vec3 at = mouth.add(aim.scale(reach));
			double spread = 0.1 + reach * 0.1;
			level.sendParticles(stream, at.x, at.y, at.z, 3, spread, spread, spread, 0.02);
		}
		if (age % HIT_TICKS == 0) {
			burn(level, mouth);
		}
	}

	private void burn(ServerLevel level, Vec3 mouth) {
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, beast.getBoundingBox().inflate(FARTHEST),
				other -> Megabeasts.isPrey(beast, other) && beast.hasLineOfSight(other))) {
			Vec3 way = victim.getBoundingBox().getCenter().subtract(mouth);
			if (way.length() < FARTHEST && way.normalize().dot(aim) > WIDTH
					&& victim.hurtServer(level, beast.damageSources().mobAttack(beast), DAMAGE)) {
				harm.accept(victim);
			}
		}
	}

	private Vec3 toTarget(LivingEntity target) {
		return target.getBoundingBox().getCenter().subtract(beast.getEyePosition()).normalize();
	}
}
