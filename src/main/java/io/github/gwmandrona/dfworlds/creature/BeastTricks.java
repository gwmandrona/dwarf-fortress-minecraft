package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.beast.Attack;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.hunt.Wounds;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.projectile.LlamaSpit;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** The one trick that each forgotten beast has, and flying for those with wings. It rears up before each, so there is time to react. */
final class BeastTricks {
	private static final int WARNING = 20;
	private static final double DUST_REACH = 6;
	private static final float DUST_DAMAGE = 5, SPIT_DAMAGE = 5;
	private static final double SWOOP_PUSH = 1.2;

	private BeastTricks() {
	}

	static void teach(Behemoth beast, GoalSelector goals) {
		Form form = beast.form();
		int color = form.ailment().color();
		switch (form.attack()) {
			case FIRE -> goals.addGoal(1, BreathGoal.ofFire(beast));
			case VAPOR -> goals.addGoal(1, new BreathGoal(beast, new DustParticleOptions(color, 1.6F), victim -> sicken(beast, victim, 1)));
			case GAS -> goals.addGoal(1, new Trick(beast, 0, 12, 220, 1, SoundEvents.BREEZE_INHALE, prey -> {
				cloud(beast, prey.position(), 3, 200);
				cloud(beast, beast.position().add(prey.position()).scale(0.5), 2.5F, 200);
			}));
			case DUST -> goals.addGoal(1, new Trick(beast, 0, DUST_REACH, 180, 1, SoundEvents.WARDEN_SNIFF, prey -> burst(beast)));
			case SPITTLE -> goals.addGoal(1, new Trick(beast, 4, 24, 100, 3, SoundEvents.FROG_LONG_JUMP, prey -> spit(beast, prey)));
			case WEBS -> goals.addGoal(1, new Trick(beast, 3, 16, 140, 1, SoundEvents.SPIDER_AMBIENT, prey -> web(beast, prey)));
			default -> {
			}
		}
		if (form.flies()) goals.addGoal(2, new Swoop(beast));
		// A sting is quicker than claws.
		goals.addGoal(3, new MeleeAttackGoal(beast, 1, true, form.attack() == Attack.STING ? 12 : 20));
	}

	/** Colored fog of the beast's poison. */
	static ParticleOptions haze(Form form, float size) { return new DustParticleOptions(form.ailment().color(), size); }

	/** @param share how long it lasts, compared with a bite */
	static void sicken(Behemoth beast, LivingEntity victim, double share) {
		for (MobEffectInstance effect : effects(beast.form(), share)) victim.addEffect(effect, beast);
	}

	private static List<MobEffectInstance> effects(Form form, double share) {
		int second = (int) (20 * share);
		return switch (form.ailment()) {
			case FEVER -> List.of(new MobEffectInstance(MobEffects.WEAKNESS, 10 * second), new MobEffectInstance(MobEffects.HUNGER, 10 * second, 1));
			case NUMBNESS -> List.of(new MobEffectInstance(MobEffects.SLOWNESS, 6 * second, 1), new MobEffectInstance(MobEffects.MINING_FATIGUE, 6 * second));
			case ROT -> List.of(new MobEffectInstance(MobEffects.WITHER, 5 * second));
			case DIZZINESS -> List.of(new MobEffectInstance(MobEffects.NAUSEA, 10 * second), new MobEffectInstance(MobEffects.SLOWNESS, 5 * second));
			case BLINDNESS -> List.of(new MobEffectInstance(MobEffects.BLINDNESS, 5 * second));
			case BLISTERS -> List.of(new MobEffectInstance(MobEffects.POISON, 6 * second));
		};
	}

	/** Leaves poison in the air. */
	static void cloud(Behemoth beast, Vec3 at, float radius, int ticks) {
		AreaEffectCloud cloud = new AreaEffectCloud(beast.level(), at.x, at.y, at.z);
		cloud.setOwner(beast);
		cloud.setRadius(radius);
		cloud.setRadiusOnUse(-0.1F);
		cloud.setRadiusPerTick(-radius / 3 / ticks);
		cloud.setWaitTime(10);
		cloud.setDuration(ticks);
		cloud.setCustomParticle(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF000000 | beast.form().ailment().color()));
		effects(beast.form(), 0.7).forEach(cloud::addEffect);
		beast.level().addFreshEntity(cloud);
	}

	private static void burst(Behemoth beast) {
		if (!(beast.level() instanceof ServerLevel level)) return;
		level.sendParticles(haze(beast.form(), 3), beast.getX(), beast.getY(0.3), beast.getZ(), 250, DUST_REACH / 2, 0.8, DUST_REACH / 2, 0);
		beast.playSound(SoundEvents.BREEZE_WHIRL, 2, 0.5F);
		for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, beast.getBoundingBox().inflate(DUST_REACH),
				other -> Megabeasts.isPrey(beast, other) && beast.hasLineOfSight(other))) {
			if (!victim.hurtServer(level, beast.damageSources().mobAttack(beast), DUST_DAMAGE)) continue;
			Vec3 away = victim.position().subtract(beast.position()).multiply(1, 0, 1).normalize();
			victim.push(away.x * 1.1, 0.45, away.z * 1.1);
			sicken(beast, victim, 0.7);
		}
	}

	private static void spit(Behemoth beast, LivingEntity prey) {
		LlamaSpit spit = new LlamaSpit(EntityTypes.LLAMA_SPIT, beast.level()) {
			@Override
			protected void onHitEntity(EntityHitResult hit) {
				if (level() instanceof ServerLevel level && hit.getEntity() instanceof LivingEntity victim
						&& victim.hurtServer(level, damageSources().spit(this, beast), SPIT_DAMAGE)) sicken(beast, victim, 0.8);
				discard();
			}
		};
		spit.setOwner(beast);
		Vec3 mouth = beast.getEyePosition().add(beast.getLookAngle().scale(beast.getBbWidth() / 2));
		spit.setPos(mouth);
		double x = prey.getX() - mouth.x, z = prey.getZ() - mouth.z, way = Math.sqrt(x * x + z * z);
		spit.shoot(x, prey.getY(0.4) - mouth.y + way * 0.12, z, 1.6F, 3);
		beast.level().addFreshEntity(spit);
		beast.playSound(SoundEvents.LLAMA_SPIT, 2, 0.6F);
	}

	private static void web(Behemoth beast, LivingEntity prey) {
		if (!(beast.level() instanceof ServerLevel level)) return;
		Vec3 mouth = beast.getEyePosition(), way = prey.getBoundingBox().getCenter().subtract(mouth);
		for (double part = 0; part < 1; part += 0.05) {
			Vec3 at = mouth.add(way.scale(part));
			level.sendParticles(ParticleTypes.ITEM_COBWEB, at.x, at.y, at.z, 2, 0.1, 0.1, 0.1, 0);
		}
		prey.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 80, 2), beast);
		if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) return;
		for (BlockPos at : List.of(prey.blockPosition(), prey.blockPosition().above())) {
			if (level.isEmptyBlock(at)) level.setBlockAndUpdate(at, Blocks.COBWEB.defaultBlockState());
		}
	}

	/** Stands still, rears up for a second, and then does it once or a few times. */
	private static final class Trick extends Goal {
		private static final int BETWEEN = 8;

		private final Behemoth beast;
		private final double nearest, farthest;
		private final int rest, times;
		private final SoundEvent warning;
		private final Consumer<LivingEntity> does;
		private int age;
		private long restUntil;

		private Trick(Behemoth beast, double nearest, double farthest, int rest, int times, SoundEvent warning, Consumer<LivingEntity> does) {
			this.beast = beast;
			this.nearest = nearest;
			this.farthest = farthest;
			this.rest = rest;
			this.times = times;
			this.warning = warning;
			this.does = does;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			LivingEntity prey = beast.getTarget();
			if (prey == null || !prey.isAlive() || beast.level().getGameTime() < restUntil || Wounds.isReeling(beast)) return false;
			double distance = beast.distanceTo(prey) - beast.getBbWidth() / 2;
			return distance >= nearest && distance <= farthest && beast.hasLineOfSight(prey);
		}

		@Override
		public boolean canContinueToUse() { return age < WARNING + BETWEEN * times && beast.getTarget() != null && !Wounds.isReeling(beast); }

		@Override
		public boolean requiresUpdateEveryTick() { return true; }

		@Override
		public void start() {
			age = 0;
			beast.getNavigation().stop();
			beast.rear(WARNING + BETWEEN * (times - 1));
			beast.playSound(warning, 2, 0.6F);
		}

		@Override
		public void stop() {
			restUntil = beast.level().getGameTime() + rest;
			Wounds.struck(beast);
		}

		@Override
		public void tick() {
			LivingEntity prey = beast.getTarget();
			if (prey == null) return;
			beast.getLookControl().setLookAt(prey, 30, 30);
			age++;
			if (age >= WARNING && (age - WARNING) % BETWEEN == 0 && age < WARNING + BETWEEN * times) does.accept(prey);
		}
	}

	/** Climbs, and comes down on its prey. This also gets it to people who feel safe on a wall. */
	private static final class Swoop extends Goal {
		private static final int CLIMB = 25, DIVE = 40, REST = 220, REST_OUT_OF_REACH = 60;
		private static final double SPEED = 0.75;

		private final Behemoth beast;
		private int age;
		private boolean done;
		private long restUntil;

		private Swoop(Behemoth beast) {
			this.beast = beast;
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			LivingEntity prey = beast.getTarget();
			return prey != null && prey.isAlive() && !Wounds.isReeling(beast) && beast.level().getGameTime() >= restUntil && beast.distanceTo(prey) > 5 && beast.distanceTo(prey) < 28 && beast.hasLineOfSight(prey);
		}

		@Override
		public boolean canContinueToUse() { return !done && !Wounds.isReeling(beast) && age < CLIMB + DIVE && beast.getTarget() != null; }

		@Override
		public boolean requiresUpdateEveryTick() { return true; }

		@Override
		public void start() {
			age = 0;
			done = false;
			beast.getNavigation().stop();
			beast.playSound(SoundEvents.ENDER_DRAGON_FLAP, 2, 0.8F);
		}

		@Override
		public void stop() {
			LivingEntity prey = beast.getTarget();
			restUntil = beast.level().getGameTime() + (prey != null && prey.getY() > beast.getY() + 3 ? REST_OUT_OF_REACH : REST);
		}

		@Override
		public void tick() {
			LivingEntity prey = beast.getTarget();
			if (prey == null || !(beast.level() instanceof ServerLevel level)) return;
			beast.lookAt(prey, 20, 30);
			beast.getLookControl().setLookAt(prey);
			age++;
			if (age % 12 == 0) beast.playSound(SoundEvents.ENDER_DRAGON_FLAP, 2, 0.8F);
			if (age <= CLIMB) {
				// Gravity takes some of this away again.
				double lift = beast.getY() > prey.getY() + 7 ? 0.05 : 0.38;
				beast.setDeltaMovement(beast.getDeltaMovement().multiply(0.8, 0, 0.8).add(0, lift, 0));
				return;
			}
			Vec3 way = prey.getBoundingBox().getCenter().subtract(beast.getBoundingBox().getCenter());
			beast.setDeltaMovement(way.normalize().scale(SPEED));
			if (beast.getBoundingBox().inflate(0.6).intersects(prey.getBoundingBox())) {
				if (beast.doHurtTarget(level, prey)) prey.push(way.normalize().x * SWOOP_PUSH, 0.3, way.normalize().z * SWOOP_PUSH);
				done = true;
			} else if (age > CLIMB + 6 && (beast.onGround() || beast.horizontalCollision)) {
				done = true;
			}
		}
	}
}
