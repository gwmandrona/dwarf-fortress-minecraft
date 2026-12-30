package io.github.gwmandrona.dfworlds.alchemy;

import net.minecraft.core.Registry;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A flask in the air. A patient one lies where it fell until an enemy comes close. */
public final class ThrownFlask extends ThrowableItemProjectile {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Alchemy.id("thrown_flask"));
	public static final EntityType<ThrownFlask> TYPE = EntityType.Builder.<ThrownFlask>of(ThrownFlask::new, MobCategory.MISC).sized(0.25F, 0.25F).clientTrackingRange(4).updateInterval(10).noSummon().build(KEY);
	private static final double WAKES = 2.5;
	private static final int WAITS = 6000;

	/** Ticks that it still lies in wait, or 0 for one in the air. */
	private int waits;

	private ThrownFlask(EntityType<ThrownFlask> type, Level level) { super(type, level); }

	ThrownFlask(Level level, LivingEntity from, ItemStack stack) { super(TYPE, from, level, stack); }

	static void init() { Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE); }

	@Override
	protected Item getDefaultItem() { return Alchemy.item(Form.FLASK); }

	@Override
	protected double getDefaultGravity() { return 0.05; }

	@Override
	public void tick() {
		if (waits <= 0) {
			super.tick();
			return;
		}
		if (!(level() instanceof ServerLevel level)) return;
		LivingEntity owner = getOwner() instanceof LivingEntity living ? living : null;
		if (--waits <= 0) {
			discard();
		} else if (waits % 4 == 0 && waits < WAITS - 20 && !level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(WAKES),
			other -> other.isAlive() && other != owner && (other instanceof Enemy || other instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == owner && owner != null) && Brewing.isFairGame(owner, other)).isEmpty()) {
			burst(level);
		}
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (!(level() instanceof ServerLevel level)) return;
		if (hit.getType() == HitResult.Type.BLOCK && Vial.in(getItem()).filter(v -> v.brew().is(Temper.PATIENT)).isPresent()) {
			waits = WAITS;
			setNoGravity(true);
			setDeltaMovement(Vec3.ZERO);
			playSound(SoundEvents.TRIPWIRE_ATTACH, 0.6F, 0.8F);
			return;
		}
		burst(level);
	}

	private void burst(ServerLevel level) {
		Vial.in(getItem()).ifPresent(vial -> {
			double reach = vial.brew().radius();
			LivingEntity owner = getOwner() instanceof LivingEntity living ? living : null;
			splash(level, position(), vial.brew().color(), reach);
			for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(reach, 2.5, reach), v -> v.isAlive() && v.distanceToSqr(getX(), v.getY(), getZ()) <= reach * reach)) {
				boolean spared = vial.brew().is(Temper.MERCIFUL) && owner != null && (victim == owner || !Brewing.isFairGame(owner, victim));
				if (spared) continue;
				// The shards tell whoever is hit who threw it.
				Powers.hurt(level, victim, owner, 1);
				Brewing.harm(level, owner, victim, vial);
			}
		});
		playSound(SoundEvents.SPLASH_POTION_BREAK, 1, 0.9F);
		discard();
	}

	/** A cloud of this color. */
	static void splash(ServerLevel level, Vec3 at, int color, double reach) {
		level.sendParticles(ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, ARGB.opaque(color)), at.x, at.y + 0.3, at.z, (int) (40 * reach), reach / 2, 0.4, reach / 2, 1);
		level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.2, at.z, 12, reach / 3, 0.2, reach / 3, 0.02);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("waits", waits);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		waits = input.getIntOr("waits", 0);
	}
}
