package io.github.gwmandrona.dfworlds.creature;

import net.minecraft.core.Registry;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What a cyclops throws. It bursts where it lands, and leaves every block as it was. */
public final class Boulder extends ThrowableProjectile {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, CreatureData.id("boulder"));
	public static final EntityType<Boulder> TYPE = EntityType.Builder.<Boulder>of(Boulder::new, MobCategory.MISC).sized(1.1F, 1.1F)
		.clientTrackingRange(8).updateInterval(2).noSummon().noSave().build(KEY);
	private static final double BURST = 1.6;
	private static final float DAMAGE = 12;
	private static final double GRAVITY = 0.05;
	private static final float SPEED = 1.25F;

	private Boulder(EntityType<Boulder> type, Level level) { super(type, level); }

	static void init() { Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE); }

	static void hurl(LivingEntity from, Vec3 hand, Vec3 at) {
		Boulder boulder = new Boulder(TYPE, from.level());
		boulder.setOwner(from);
		boulder.setPos(hand);
		Vec3 way = at.subtract(hand);
		double flat = Math.sqrt(way.x * way.x + way.z * way.z), ticks = flat / SPEED;
		// High enough to come down where it should.
		boulder.shoot(way.x, way.y + GRAVITY * ticks * ticks / 2, way.z, (float) Math.max(0.4, Math.hypot(flat, way.y + GRAVITY * ticks * ticks / 2) / Math.max(1, ticks)), 1.5F);
		from.level().addFreshEntity(boulder);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
	}

	@Override
	protected double getDefaultGravity() { return GRAVITY; }

	@Override
	protected float getAirDrag() { return 1; }

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (!(level() instanceof ServerLevel level)) return;
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.COBBLESTONE.defaultBlockState()), getX(), getY() + 0.5, getZ(), 90, 0.7, 0.5, 0.7, 0.25);
		playSound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 3, 0.5F);
		if (getOwner() instanceof Mob thrower) {
			for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(BURST), other -> Megabeasts.isPrey(thrower, other))) {
				if (!victim.hurtServer(level, damageSources().mobProjectile(this, thrower), DAMAGE)) continue;
				Vec3 away = victim.position().subtract(position()).multiply(1, 0, 1).normalize();
				MonsterMoves.push(victim, away.scale(0.7), 0.35);
			}
		}
		discard();
	}

	@Override
	protected boolean canHitEntity(Entity other) { return super.canHitEntity(other) && other != getOwner(); }
}
