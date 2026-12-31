package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.monster.Move;
import io.github.gwmandrona.dfworlds.hunt.Wounds;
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
	/** How far behind the mouth the stream already burns, so that nobody is safe under a long neck. */
	private static final double BEHIND = 3;
	/** How much higher a dragon holds its head before it lowers it to breathe. */
	private static final double RAISED = 1.2;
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
	private final double nearest;
	private final double farthest;
	private Vec3 aim;
	private int age;
	private long restUntil;

	static BreathGoal ofFire(PathfinderMob beast) {
		return new BreathGoal(beast, ParticleTypes.FLAME, victim -> victim.igniteForSeconds(4));
	}

	/** The fire of a dragon reaches farther, and comes from the end of a long neck. */
	static BreathGoal ofDragon(LegendaryBeast dragon, double nearest, double farthest) {
		return new BreathGoal(dragon, ParticleTypes.FLAME, victim -> victim.igniteForSeconds(4), nearest, farthest);
	}

	/** @param harm what it does to whoever it hits, on top of the damage */
	BreathGoal(PathfinderMob beast, ParticleOptions stream, Consumer<LivingEntity> harm) {
		this(beast, stream, harm, NEAREST, FARTHEST);
	}

	private BreathGoal(PathfinderMob beast, ParticleOptions stream, Consumer<LivingEntity> harm, double nearest, double farthest) {
		this.nearest = nearest;
		this.farthest = farthest;
		this.beast = beast;
		this.stream = stream;
		this.harm = harm;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		LivingEntity target = beast.getTarget();
		if (target == null || beast.level().getGameTime() < restUntil || Wounds.isReeling(beast)) {
			return false;
		}
		if (beast instanceof LegendaryBeast dragon && beast.level().getGameTime() < dragon.nextMoveAt) {
			return false;
		}
		double distance = beast.distanceTo(target);
		return distance > nearest && distance < farthest && beast.hasLineOfSight(target);
	}

	@Override
	public boolean canContinueToUse() {
		return age < TOTAL_TICKS && beast.getTarget() != null && !Wounds.isReeling(beast);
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
		if (beast instanceof LegendaryBeast dragon) {
			dragon.begin(Move.FIRE);
		}
		beast.playSound(SoundEvents.ENDER_DRAGON_GROWL, 1.5F, 1.2F);
	}

	@Override
	public void stop() {
		restUntil = beast.level().getGameTime() + REST_TICKS;
		if (beast instanceof LegendaryBeast dragon) {
			dragon.begin(null);
			dragon.nextMoveAt = beast.level().getGameTime() + MonsterMoves.PAUSE;
		}
	}

	@Override
	public void tick() {
		LivingEntity target = beast.getTarget();
		if (target == null || !(beast.level() instanceof ServerLevel level)) {
			return;
		}
		age++;
		beast.getLookControl().setLookAt(target);
		if (beast instanceof LegendaryBeast) {
			// Its whole body turns, or the head would look elsewhere than the fire goes.
			beast.setYRot((float) Math.toDegrees(Math.atan2(aim.z, aim.x)) - 90);
			beast.setYBodyRot(beast.getYRot());
		}
		aim = aim.lerp(toTarget(target), TURN).normalize();
		Vec3 mouth = beast instanceof LegendaryBeast dragon ? dragon.mouth(aim) : beast.getEyePosition().add(aim.scale(beast.getBbWidth() / 2));
		if (age < WARNING_TICKS) {
			level.sendParticles(ParticleTypes.LARGE_SMOKE, mouth.x, mouth.y + (beast instanceof LegendaryBeast ? RAISED : 0), mouth.z, 3, 0.2, 0.2, 0.2, 0.01);
			return;
		}
		// A dragon's jaws are long, and the fire should not show below its neck.
		for (double reach = beast instanceof LegendaryBeast ? 2 : 0; reach < farthest - beast.getEyePosition().distanceTo(mouth) + beast.getBbWidth() / 2; reach += 1) {
			Vec3 at = mouth.add(aim.scale(reach));
			double spread = 0.1 + reach * 0.1;
			level.sendParticles(stream, at.x, at.y, at.z, 3, spread, spread, spread, 0.02);
		}
		if (age % HIT_TICKS == 0) {
			burn(level, beast instanceof LegendaryBeast ? mouth.subtract(aim.scale(BEHIND)) : mouth);
		}
	}

	private void burn(ServerLevel level, Vec3 from) {
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, beast.getBoundingBox().inflate(farthest),
				other -> Megabeasts.isPrey(beast, other) && beast.hasLineOfSight(other))) {
			Vec3 way = victim.getBoundingBox().getCenter().subtract(from);
			if (way.length() < farthest && way.normalize().dot(aim) > WIDTH
					&& victim.hurtServer(level, beast.damageSources().mobAttack(beast), DAMAGE)) {
				harm.accept(victim);
			}
		}
	}

	private Vec3 toTarget(LivingEntity target) {
		return target.getBoundingBox().getCenter().subtract(beast.getEyePosition()).normalize();
	}
}
