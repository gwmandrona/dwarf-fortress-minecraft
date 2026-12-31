package io.github.gwmandrona.dfworlds.fighting;

import java.util.List;
import io.github.gwmandrona.dfworlds.hunt.Wounds;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.phys.Vec3;

/** An enemy is about to use a move, and shows it. */
final class Windup {
	/** Ticks between the first sign and the move. A shot takes longer, because there is less to see. */
	static final int LENGTH = 18, AIMING = 26;
	/** From then on they cannot turn any more, so that whoever steps aside is safe. */
	private static final int COMMITTED = 7;
	private static final double SEEN = 24, STEPPED = 1.2;
	/** No enemy strikes harder with a move than this, compared with a plain blow. */
	private static final double MOST = 1.25, MOST_HEAVY = 1.5;

	private final Mob mob;
	private final Move move;
	private final Weapon weapon;
	private final double strength;
	private final int length;
	final LivingEntity target;
	private int age;
	private Vec3 way = Vec3.ZERO, spot = Vec3.ZERO;
	private boolean threatened;

	/** @param strength of the blow, 1 for the usual */
	Windup(Mob mob, LivingEntity target, Move move, Weapon weapon, double strength) {
		this.mob = mob;
		this.target = target;
		this.move = move;
		this.weapon = weapon;
		this.strength = strength;
		length = move.sign() == Sign.AIM ? AIMING : LENGTH;
		ServerLevel level = (ServerLevel) mob.level();
		mob.getNavigation().stop();
		Techniques.sound(mob, SoundEvents.NOTE_BLOCK_BELL.value(), 1, move.sign() == Sign.HEAVY ? 0.6F : move.sign() == Sign.GUARD ? 1.8F : 1.1F);
		List<ServerPlayer> watching = level.getPlayers(player -> player.distanceTo(mob) < SEEN);
		watching.forEach(player -> FightingPayloads.cue(player, mob, move, length));
		mob.swing(InteractionHand.OFF_HAND, SwingAnimation.DEFAULT, true);
	}

	Move move() {
		return move;
	}

	/** @return false once the move has begun, or if it came to nothing */
	boolean tick() {
		if (!(mob.level() instanceof ServerLevel level) || !mob.isAlive() || !target.isAlive() || Combatants.isStaggered(mob) || Combatants.isWeak(mob) || Wounds.isReeling(mob)) {
			return false;
		}
		age++;
		mob.getNavigation().stop();
		if (age <= length - COMMITTED) {
			mob.lookAt(target, 60, 60);
			mob.setYBodyRot(mob.getYRot());
			way = target.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
			spot = target.position();
			threatened = mob.distanceTo(target) <= Techniques.range(move, weapon) + 1.5;
		} else {
			mob.setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
			mob.setYHeadRot(mob.getYRot());
			mob.setYBodyRot(mob.getYRot());
		}
		if (age % 2 == 0) {
			double close = 1 - age / (double) length;
			for (int i = 0; i < 3; i++) {
				Vec3 at = mob.position().add(Vec3.directionFromRotation(0, age * 31 + i * 120).scale(0.3 + close * 0.9)).add(0, mob.getBbHeight() * 0.75, 0);
				level.sendParticles(new DustParticleOptions(move.sign().color(), 1.3F), at.x, at.y, at.z, 1, 0, 0, 0, 0);
			}
		}
		if (age < length) {
			return true;
		}
		if (mob.getTarget() == null && !Duels.isDueling(mob)) {
			mob.setTarget(target);
		}
		double power = Math.min(move.power(), move.sign() == Sign.HEAVY ? MOST_HEAVY : MOST) * strength;
		Techniques.begin(mob, move, weapon, way, power, this::done);
		return false;
	}

	/** Whoever was not hurt has read it, if they did something for it. */
	private void done(Techniques.Act act) {
		if (!(target instanceof ServerPlayer player) || !player.isAlive() || !threatened || act.struck.contains(player) || player.isCreative()) {
			return;
		}
		boolean read = switch (move.sign()) {
			case GUARD -> !act.answered && player.distanceTo(mob) < 6;
			case AIM -> act.held || !mob.hasLineOfSight(player) || player.position().distanceTo(spot) > STEPPED;
			default -> act.held || player.position().distanceTo(spot) > 0.5 || Combatants.of(player).evadingUntil > player.level().getGameTime() - 12;
		};
		if (read) {
			Combatants.read(player, mob, move);
		}
	}
}
