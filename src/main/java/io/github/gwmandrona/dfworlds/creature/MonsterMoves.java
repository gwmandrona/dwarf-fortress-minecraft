package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.monster.Move;
import io.github.gwmandrona.dfworlds.monster.Poser;
import io.github.gwmandrona.dfworlds.hunt.Wounds;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * How the legendary monsters fight. Each has plain blows that take a moment to land, and moves of its own. Before those it
 * stops, shows what is coming, and no longer turns with whoever it is meant for, so there is time to get away.
 */
final class MonsterMoves {
	private static final double FIRE_REACH = 14, FIRE_NEAREST = 5.5;
	/** Ticks between one move and the next, so that nobody is overwhelmed. */
	static final int PAUSE = 35;

	private MonsterMoves() {
	}

	static void teach(LegendaryBeast beast, GoalSelector goals) {
		goals.addGoal(0, new Helpless(beast));
		for (Move move : beast.breed().moves()) {
			goals.addGoal(1, switch (move) {
				case FIRE -> BreathGoal.ofDragon(beast, FIRE_NEAREST, FIRE_REACH);
				case SNATCH -> new Snatch(beast);
				case CHARGE -> new Charge(beast);
				default -> new Perform(beast, move);
			});
		}
		goals.addGoal(3, new Blow(beast));
	}

	// --- Helpers ------------------------------------------------------------------------------------------------------

	/** The space between their sides, or 0 if they touch. */
	private static double gap(Entity a, Entity b) {
		AABB one = a.getBoundingBox(), two = b.getBoundingBox();
		double x = Math.max(0, Math.max(one.minX - two.maxX, two.minX - one.maxX)), y = Math.max(0, Math.max(one.minY - two.maxY, two.minY - one.maxY)),
			z = Math.max(0, Math.max(one.minZ - two.maxZ, two.minZ - one.maxZ));
		return Math.sqrt(x * x + y * y + z * z);
	}

	private static List<LivingEntity> around(LegendaryBeast beast, double reach, Predicate<LivingEntity> which) {
		return beast.level().getEntitiesOfClass(LivingEntity.class, beast.getBoundingBox().inflate(reach),
			other -> Megabeasts.isPrey(beast, other) && gap(beast, other) <= reach && beast.hasLineOfSight(other) && which.test(other));
	}

	private static Vec3 ahead(LegendaryBeast beast) { return Vec3.directionFromRotation(0, beast.yBodyRot); }

	/** @param cosine 0 for all of the half before it, 1 for nothing but a line */
	private static boolean isAhead(LegendaryBeast beast, Entity other, double cosine) {
		Vec3 way = other.position().subtract(beast.position()).multiply(1, 0, 1);
		return way.lengthSqr() < 0.5 || way.normalize().dot(ahead(beast)) >= cosine;
	}

	private static Vec3 away(Entity from, Entity to) {
		Vec3 way = to.position().subtract(from.position()).multiply(1, 0, 1);
		return way.lengthSqr() < 1.0E-4 ? Vec3.ZERO : way.normalize();
	}

	/** Players only move when they are told to. Whoever stands firm is moved less. */
	static void push(LivingEntity victim, Vec3 way, double up) {
		double share = 1 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
		if (share <= 0) return;
		victim.push(way.x * share, up * share, way.z * share);
		victim.syncVelocity = true;
	}

	/** @param share of what a plain blow does. A raised shield stops it. */
	private static boolean harm(LegendaryBeast beast, LivingEntity victim, double share) {
		return beast.level() instanceof ServerLevel level && victim.hurtServer(level, beast.damageSources().mobAttack(beast), (float) (beast.getAttributeValue(Attributes.ATTACK_DAMAGE) * share));
	}

	private static ParticleOptions dustOf(ServerLevel level, BlockPos ground, Entity beast) {
		BlockState state = level.getBlockState(ground);
		return new BlockParticleOption(ParticleTypes.BLOCK, state.isAir() ? level.getBlockState(beast.blockPosition().below()) : state);
	}

	// --- Plain blows --------------------------------------------------------------------------------------------------

	/** Walks up to its prey and strikes. The blow lands only if the prey is still there. */
	private static final class Blow extends Goal {
		private static final int REST = 24, PATH_AGAIN = 8;

		private final LegendaryBeast beast;
		private int landsIn = -1, rest, path;

		private Blow(LegendaryBeast beast) {
			this.beast = beast;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() { return beast.getTarget() != null && beast.getTarget().isAlive(); }

		@Override
		public boolean requiresUpdateEveryTick() { return true; }

		@Override
		public void start() {
			beast.setAggressive(true);
			landsIn = -1;
			path = 0;
		}

		@Override
		public void stop() {
			beast.setAggressive(false);
			beast.getNavigation().stop();
		}

		@Override
		public void tick() {
			LivingEntity prey = beast.getTarget();
			if (prey == null || !(beast.level() instanceof ServerLevel level)) return;
			beast.getLookControl().setLookAt(prey, 30, 30);
			double reach = beast.breed().reach();
			boolean near = gap(beast, prey) <= reach && beast.hasLineOfSight(prey);
			if (near && gap(beast, prey) < reach * 0.6) beast.getNavigation().stop();
			else if (--path <= 0) {
				path = PATH_AGAIN;
				beast.getNavigation().moveTo(prey, 1);
			}
			if (rest > 0) rest--;
			if (landsIn > 0 && --landsIn == 0) land(level, prey);
			if (landsIn <= 0 && rest == 0 && near) {
				beast.swing();
				landsIn = Poser.BLOW_LANDS;
				// Seven heads take turns quickly, and one alone does not.
				rest = beast.breed() == Breed.HYDRA ? 12 + (7 - beast.headsLeft()) * 3 : REST;
			}
		}

		private void land(ServerLevel level, LivingEntity prey) {
			if (beast.breed() == Breed.HYDRA) {
				// Each bite may go to someone else.
				List<LivingEntity> all = around(beast, beast.breed().reach(), other -> isAhead(beast, other, -0.4));
				if (!all.isEmpty()) beast.doHurtTarget(level, all.get(beast.getRandom().nextInt(all.size())));
			} else if (gap(beast, prey) <= beast.breed().reach() + 0.4 && beast.hasLineOfSight(prey)) {
				beast.doHurtTarget(level, prey);
			}
		}
	}

	// --- Moves --------------------------------------------------------------------------------------------------------

	/** Stands still, shows what is coming, and does it. */
	private static class Perform extends Goal {
		final LegendaryBeast beast;
		private final Move move;
		int age;
		private long restUntil;

		private Perform(LegendaryBeast beast, Move move) {
			this.beast = beast;
			this.move = move;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			LivingEntity prey = beast.getTarget();
			long now = beast.level().getGameTime();
			if (prey == null || !prey.isAlive() || now < restUntil || now < beast.nextMoveAt || Wounds.isReeling(beast) || !beast.onGround() && !beast.isInWater()) return false;
			double gap = gap(beast, prey);
			return gap >= move.nearest() && gap <= move.farthest() && beast.hasLineOfSight(prey) && wants(prey);
		}

		/** Whether this is the moment for it. */
		boolean wants(LivingEntity prey) {
			return switch (move) {
				// A kick is for whoever is right before its feet, and a gust for whoever keeps away or shoots.
				case KICK -> isAhead(beast, prey, 0.5);
				case GUST -> gap(beast, prey) > 2.5 || beast.getRandom().nextInt(40) == 0;
				default -> true;
			};
		}

		@Override
		public boolean canContinueToUse() { return age < move.length() && !Wounds.isReeling(beast); }

		@Override
		public boolean isInterruptable() { return true; }

		@Override
		public boolean requiresUpdateEveryTick() { return true; }

		@Override
		public void start() {
			age = 0;
			beast.getNavigation().stop();
			beast.begin(move);
			SoundEvent warning = switch (move) {
				case TAIL -> SoundEvents.ENDER_DRAGON_GROWL;
				case FRENZY -> SoundEvents.HOGLIN_ANGRY;
				case GUST, SNATCH -> SoundEvents.PHANTOM_SWOOP;
				case SLAM -> SoundEvents.IRON_GOLEM_REPAIR;
				case CHARGE -> SoundEvents.RAVAGER_ROAR;
				default -> SoundEvents.PIGLIN_BRUTE_ANGRY;
			};
			beast.playSound(warning, 2, 0.6F);
		}

		@Override
		public void stop() {
			beast.begin(null);
			Wounds.struck(beast);
			restUntil = beast.level().getGameTime() + move.rest();
			beast.nextMoveAt = beast.level().getGameTime() + PAUSE;
		}

		@Override
		public void tick() {
			age++;
			LivingEntity prey = beast.getTarget();
			if (prey != null && age < move.warning() - 6) face(prey);
			if (beast.level() instanceof ServerLevel level) act(level, prey);
		}

		final void face(LivingEntity prey) {
			beast.lookAt(prey, 20, 30);
			beast.getLookControl().setLookAt(prey);
		}

		void act(ServerLevel level, LivingEntity prey) {
			switch (move) {
				case TAIL -> {
					if (age != move.warning() + 3) return;
					beast.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.5F);
					level.sendParticles(ParticleTypes.CLOUD, beast.getX(), beast.getY(0.15), beast.getZ(), 40, 3, 0.2, 3, 0.05);
					for (LivingEntity victim : around(beast, move.farthest(), any -> true)) if (harm(beast, victim, 0.7)) push(victim, away(beast, victim).scale(1.4), 0.45);
				}
				case FRENZY -> {
					if (age < move.warning() || age > move.length() - 6 || (age - move.warning()) % Move.FRENZY_BITE != 0) return;
					beast.playSound(SoundEvents.EVOKER_FANGS_ATTACK, 1.5F, 0.7F);
					// The fewer heads are left, the less there is to fear.
					for (LivingEntity victim : around(beast, move.farthest(), other -> isAhead(beast, other, -0.2))) harm(beast, victim, 0.5 + 0.1 * beast.headsLeft());
				}
				case GUST -> {
					if (age < move.warning() || (age - move.warning()) % 6 != 0 || age > move.warning() + 12) return;
					beast.playSound(SoundEvents.ENDER_DRAGON_FLAP, 3, 0.6F);
					Vec3 way = ahead(beast);
					for (int i = 1; i < 9; i++) level.sendParticles(ParticleTypes.CLOUD, beast.getX() + way.x * i, beast.getY() + 0.6, beast.getZ() + way.z * i, 6, i * 0.25, 0.4, i * 0.25, 0.15);
					for (LivingEntity victim : around(beast, move.farthest(), other -> isAhead(beast, other, 0.5))) push(victim, away(beast, victim).scale(0.75), 0.24);
					// Arrows come back down before they reach it.
					level.getEntitiesOfClass(AbstractArrow.class, beast.getBoundingBox().inflate(6), arrow -> !arrow.onGround())
						.forEach(arrow -> arrow.setDeltaMovement(arrow.getDeltaMovement().scale(-0.2)));
				}
				case SLAM -> {
					int since = age - move.warning();
					if (since == 0) beast.playSound(SoundEvents.ANVIL_LAND, 2, 0.4F);
					// The shock is seen running outwards, and hits whoever stands on the ground when it comes to them.
					if (since < 0 || since > 7) return;
					double inner = since - 1, outer = since;
					for (int i = 0; i < 24; i++) {
						double angle = i * Math.PI / 12, far = beast.getBbWidth() / 2 + outer;
						BlockPos ground = BlockPos.containing(beast.getX() + Math.cos(angle) * far, beast.getY() - 0.5, beast.getZ() + Math.sin(angle) * far);
						level.sendParticles(dustOf(level, ground, beast), ground.getX() + 0.5, beast.getY() + 0.1, ground.getZ() + 0.5, 4, 0.3, 0.1, 0.3, 0.3);
					}
					for (LivingEntity victim : around(beast, move.farthest(), other -> other.onGround() && gap(beast, other) > inner - 0.001 && gap(beast, other) <= outer || since == 0 && gap(beast, other) == 0)) {
						if (harm(beast, victim, since < 2 ? 1 : 0.6)) push(victim, away(beast, victim).scale(0.5), 0.6);
					}
				}
				case SWEEP -> {
					if (age != move.warning() + 1) return;
					beast.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2, 0.4F);
					Vec3 way = ahead(beast), side = new Vec3(way.z, 0, -way.x);
					for (LivingEntity victim : around(beast, move.farthest(), other -> isAhead(beast, other, 0))) {
						if (harm(beast, victim, 1.1)) push(victim, away(beast, victim).add(side).scale(1.1), 0.4);
					}
				}
				case KICK -> {
					if (age != move.warning()) return;
					beast.playSound(SoundEvents.PLAYER_ATTACK_KNOCKBACK, 2, 0.5F);
					around(beast, move.farthest(), other -> isAhead(beast, other, 0.6)).stream().findFirst().filter(victim -> harm(beast, victim, 0.6))
						.ifPresent(victim -> push(victim, away(beast, victim).scale(1.2), 0.85));
				}
				case HURL -> {
					if (age == 8) {
						beast.playSound(SoundEvents.MACE_SMASH_GROUND, 2, 0.5F);
						Vec3 at = beast.position().add(ahead(beast));
						level.sendParticles(dustOf(level, BlockPos.containing(at).below(), beast), at.x, at.y + 0.2, at.z, 40, 0.6, 0.2, 0.6, 0.2);
					}
					// It keeps its eye on whoever it means until it throws.
					if (prey == null || age > move.warning()) return;
					face(prey);
					if (age == move.warning()) Boulder.hurl(beast, beast.position().add(ahead(beast).scale(1.6)).add(0, beast.getBbHeight() * 0.95, 0), prey.position().add(0, prey.getBbHeight() * 0.4, 0));
				}
				case FLURRY -> {
					for (int i = 0; i < Move.FLURRY_BLOWS.length; i++) {
						if (age == Move.FLURRY_BLOWS[i] - 9 && prey != null) {
							face(prey);
							// One step nearer before each blow.
							Vec3 step = away(beast, prey).scale(gap(beast, prey) > 1 ? 0.45 : 0);
							beast.push(step.x, 0, step.z);
						}
						if (age != Move.FLURRY_BLOWS[i]) continue;
						boolean last = i == Move.FLURRY_BLOWS.length - 1;
						beast.playSound(SoundEvents.MACE_SMASH_GROUND, last ? 2 : 1, last ? 0.6F : 0.9F);
						Vec3 at = beast.position().add(ahead(beast).scale(beast.getBbWidth() / 2 + 1.6));
						level.sendParticles(dustOf(level, BlockPos.containing(at).below(), beast), at.x, at.y + 0.1, at.z, last ? 50 : 20, 0.9, 0.1, 0.9, 0.2);
						for (LivingEntity victim : around(beast, 2.6, other -> isAhead(beast, other, 0.3))) if (harm(beast, victim, last ? 1.4 : 0.8)) push(victim, away(beast, victim).scale(last ? 1 : 0.2), last ? 0.5 : 0.1);
					}
				}
				default -> { }
			}
		}
	}

	/** Climbs, dives with its claws ahead, and takes someone up with it. */
	private static final class Snatch extends Perform {
		private static final double DIVE = 0.85, HIGH = 9;
		private static final float LETS_GO = 8;
		private static final int DIVES = 50, CARRIES = 60;

		private int carriedFor, fellFor;
		private double floor;
		private boolean done;

		private Snatch(LegendaryBeast beast) { super(beast, Move.SNATCH); }

		@Override
		boolean wants(LivingEntity prey) { return beast.level().canSeeSky(beast.blockPosition().above((int) Math.ceil(beast.getBbHeight()))) || prey.getY() > beast.getY() + 3; }

		@Override
		public boolean canContinueToUse() { return !done && super.canContinueToUse() && (beast.isVehicle() || beast.getTarget() != null); }

		@Override
		public void start() {
			super.start();
			carriedFor = 0;
			fellFor = 0;
			done = false;
		}

		@Override
		public void stop() {
			super.stop();
			beast.ejectPassengers();
		}

		@Override
		void act(ServerLevel level, LivingEntity prey) {
			if (age % 9 == 1) beast.playSound(SoundEvents.ENDER_DRAGON_FLAP, 2, 0.7F);
			if (beast.isVehicle()) {
				carry();
			} else if (carriedFor > 0 || prey == null) {
				// They got loose.
				done = true;
			} else if (age <= Move.SNATCH.warning()) {
				// Gravity takes some of this away again.
				beast.setDeltaMovement(beast.getDeltaMovement().multiply(0.8, 0, 0.8).add(0, beast.getY() > prey.getY() + 8 ? 0.05 : 0.4, 0));
				face(prey);
			} else {
				dive(level, prey);
			}
		}

		private void dive(ServerLevel level, LivingEntity prey) {
			face(prey);
			Vec3 way = prey.getBoundingBox().getCenter().add(0, 0.5, 0).subtract(beast.position());
			beast.setDeltaMovement(way.normalize().scale(DIVE));
			if (beast.getBoundingBox().inflate(0.4).intersects(prey.getBoundingBox())) {
				floor = prey.getY();
				if (!harm(beast, prey, 0.5)) {
					// A shield, or something else that turned its claws away.
					done = true;
				} else if (prey.getBbHeight() > 2.2 || prey.isPassenger() || !prey.startRiding(beast, true, true)) {
					push(prey, away(beast, prey).scale(1.2), 0.4);
					done = true;
				} else if (prey instanceof ServerPlayer player) {
					player.sendOverlayMessage(Component.literal("It has you. Strike hard, or sneak to wriggle out."));
				}
			} else if (++fellFor > DIVES || fellFor > 8 && (beast.onGround() || beast.horizontalCollision)) {
				done = true;
			}
		}

		private void carry() {
			carriedFor++;
			Vec3 way = ahead(beast).scale(0.25);
			beast.setDeltaMovement(way.x, 0.42, way.z);
			if (beast.hurtWhileCarrying() >= LETS_GO || beast.getY() > floor + HIGH || carriedFor > CARRIES || carriedFor > 5 && beast.verticalCollision) {
				beast.ejectPassengers();
				beast.playSound(SoundEvents.PHANTOM_AMBIENT, 3, 0.5F);
				done = true;
			}
		}
	}

	/** Runs in a straight line. It hits whatever is in the way, also walls. */
	private static final class Charge extends Perform {
		private static final double SPEED = 0.72;
		private static final int GETS_GOING = 4;

		private final Set<Entity> struck = new HashSet<>();
		private Vec3 way = Vec3.ZERO;
		private boolean done;

		private Charge(LegendaryBeast beast) { super(beast, Move.CHARGE); }

		@Override
		public boolean canContinueToUse() { return !done && super.canContinueToUse(); }

		@Override
		public void start() {
			super.start();
			struck.clear();
			done = false;
		}

		@Override
		void act(ServerLevel level, LivingEntity prey) {
			int since = age - Move.CHARGE.warning();
			if (age % 8 == 0 && since < 0) beast.playSound(SoundEvents.HOGLIN_STEP, 1.5F, 0.5F);
			if (since == -6 && prey != null) way = away(beast, prey);
			if (since < 0) return;
			float yaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90;
			beast.setYRot(yaw);
			beast.setYBodyRot(yaw);
			beast.setYHeadRot(yaw);
			beast.setDeltaMovement(way.x * SPEED, beast.getDeltaMovement().y, way.z * SPEED);
			if (since % 4 == 0) beast.playSound(SoundEvents.RAVAGER_STEP, 1.5F, 0.8F);
			for (LivingEntity victim : around(beast, 0.7, other -> isAhead(beast, other, 0.2) && !struck.contains(other))) {
				struck.add(victim);
				if (harm(beast, victim, 1.3)) push(victim, way.scale(1.3), 0.55);
			}
			if (since > GETS_GOING && beast.horizontalCollision) {
				beast.playSound(SoundEvents.RAVAGER_STUNNED, 2, 0.8F);
				Vec3 head = beast.position().add(way.scale(beast.getBbWidth() / 2 + 0.3)).add(0, 2, 0);
				level.sendParticles(dustOf(level, BlockPos.containing(head), beast), head.x, head.y, head.z, 60, 0.5, 0.8, 0.5, 0.2);
				beast.daze(Move.DAZED.length());
				done = true;
			}
			// It is no fool: it stops before a cliff.
			BlockPos next = BlockPos.containing(beast.position().add(way.scale(beast.getBbWidth() / 2 + 1)));
			boolean floor = false;
			for (int down = 0; down < 5 && !floor; down++) floor = !level.getBlockState(next.below(down)).isAir();
			if (!floor) {
				beast.setDeltaMovement(Vec3.ZERO);
				done = true;
			}
		}
	}

	/** Dazed, or with an arrow in its only eye. */
	private static final class Helpless extends Goal {
		private final LegendaryBeast beast;
		private int age;

		private Helpless(LegendaryBeast beast) {
			this.beast = beast;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		@Override
		public boolean canUse() { return beast.isDazed() || beast.isBlind(); }

		@Override
		public boolean requiresUpdateEveryTick() { return true; }

		@Override
		public void start() {
			age = 0;
			beast.getNavigation().stop();
			if (beast.isDazed()) beast.begin(Move.DAZED);
		}

		@Override
		public void stop() {
			beast.daze(0);
			beast.begin(null);
		}

		@Override
		public void tick() {
			age++;
			if (beast.isDazed()) {
				if (age % 20 == 0 && beast.level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.CRIT, beast.getX(), beast.getY(1.05), beast.getZ(), 10, 0.5, 0.1, 0.5, 0);
				if (age >= Move.DAZED.length()) beast.daze(0);
				return;
			}
			// It stumbles about, but it cannot strike anyone.
			if (age % 25 == 1) {
				double angle = beast.getRandom().nextDouble() * Math.PI * 2;
				beast.getNavigation().moveTo(beast.getX() + Math.cos(angle) * 5, beast.getY(), beast.getZ() + Math.sin(angle) * 5, 0.8);
				beast.playSound(SoundEvents.ZOGLIN_ANGRY, 1.5F, 0.5F);
			}
		}
	}
}
