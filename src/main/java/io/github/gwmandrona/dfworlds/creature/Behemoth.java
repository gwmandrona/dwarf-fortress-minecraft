package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.beast.Attack;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.beast.Shape;
import io.github.gwmandrona.dfworlds.beast.Stuff;
import io.github.gwmandrona.dfworlds.beast.Telling;
import io.github.gwmandrona.dfworlds.smithing.Blows;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A forgotten beast, titan or demon, or something smaller that comes out at night. Its {@link Form} decides on everything: body, strength, weakness and tricks. */
public final class Behemoth extends Monster implements Marvel {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, CreatureData.id("behemoth"));
	public static final EntityType<Behemoth> TYPE = EntityType.Builder.<Behemoth>of(Behemoth::new, MobCategory.MONSTER).sized(2, 2)
		.clientTrackingRange(10).notInPeaceful().noLootTable().build(KEY);

	private static final EntityDataAccessor<String> FORM = SynchedEntityData.defineId(Behemoth.class, EntityDataSerializers.STRING);
	/** True while it rears up for a trick. */
	private static final EntityDataAccessor<Boolean> REARS = SynchedEntityData.defineId(Behemoth.class, EntityDataSerializers.BOOLEAN);

	private static final byte STRIKE = 4;
	public static final int STRIKE_TICKS = 10;
	/** What a hard body does to blades and arrows, and what a weakness does to it. */
	private static final float BLUNTED = 0.5F, GLANCED = 0.4F, PICKED = 2.5F, SMASHED = 1.6F, MELTED = 3, BOTTLED = 10;
	private static final int TELL_AGAIN = 200;
	private static final double DRINK = 8;
	private static final double DRIP_REACH = 4;
	private static final double SWIM = 0.03;

	private Form form;
	private boolean armed;
	private int rearsFor;
	private long toldAt = -TELL_AGAIN;
	/** Players who know what it looks like. */
	private final Set<UUID> witnesses = new HashSet<>();

	/** Only for drawing it. */
	private int strike;
	private float rearing, rearingBefore, aloft, aloftBefore;

	private Behemoth(EntityType<Behemoth> type, Level level) {
		super(type, level);
		xpReward = 50;
		setPathfindingMalus(PathType.WATER, 0);
	}

	static void init() {
		Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE);
		FabricDefaultAttributeRegistry.register(TYPE, attributes());
	}

	private static AttributeSupplier.Builder attributes() {
		return createMonsterAttributes().add(Attributes.MAX_HEALTH, 250).add(Attributes.ATTACK_DAMAGE, 12).add(Attributes.MOVEMENT_SPEED, 0.3)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.8).add(Attributes.ATTACK_KNOCKBACK, 1.2).add(Attributes.FOLLOW_RANGE, 32).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(FORM, "");
		data.define(REARS, false);
	}

	/** What it is, or null as long as a client has not been told. */
	public Form form() { return form; }

	/** Gives it a body, and the strength that goes with it. */
	public void setForm(Form form) {
		boolean isNew = this.form == null;
		float share = getHealth() / getMaxHealth();
		entityData.set(FORM, form.write());
		wear(form);
		set(Attributes.SCALE, form.size().scale());
		refreshDimensions();
		set(Attributes.MAX_HEALTH, form.health());
		set(Attributes.ATTACK_DAMAGE, form.damage());
		set(Attributes.MOVEMENT_SPEED, form.pace());
		boolean great = form.size().isGreat();
		set(Attributes.ATTACK_KNOCKBACK, !great ? 0.3 : form.attack() == Attack.NONE ? 2.5 : 1.2);
		set(Attributes.KNOCKBACK_RESISTANCE, great || form.size() == Form.Size.HULKING ? 0.8 : form.size() == Form.Size.LANKY ? 0.5 : 0);
		if (!great) xpReward = (int) Math.max(3, form.health() / 5);
		if (form.stuff().weakness() == Stuff.Weakness.WATER) setPathfindingMalus(PathType.WATER, -1);
		setHealth(isNew ? getMaxHealth() : share * getMaxHealth());
	}

	private void wear(Form form) {
		this.form = form;
		refreshDimensions();
	}

	private void set(Holder<Attribute> attribute, double value) { getAttribute(attribute).setBaseValue(value); }

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (FORM.equals(accessor) && level().isClientSide()) {
			Form told = Form.read(entityData.get(FORM));
			if (told != null) wear(told);
		}
	}

	@Override
	protected EntityDimensions getDefaultDimensions(Pose pose) {
		// Minecraft asks before the constructor is through.
		return form == null ? super.getDefaultDimensions(pose)
			: EntityDimensions.scalable((float) form.width(), (float) form.height()).withEyeHeight((float) form.height() * 0.8F);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		if (form != null) output.putString("Form", form.write());
		output.store("Witnesses", UUIDUtil.CODEC.listOf(), List.copyOf(witnesses));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		Form saved = Form.read(input.getStringOr("Form", ""));
		if (saved != null) {
			// Its strength was saved along with its other attributes.
			float health = getHealth();
			setForm(saved);
			setHealth(health);
		}
		witnesses.clear();
		witnesses.addAll(input.read("Witnesses", UUIDUtil.CODEC.listOf()).orElse(List.of()));
	}

	// --- What it does -------------------------------------------------------------------------------------------------

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(7, new RandomStrollGoal(this, 0.6));
		goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 16));
		goalSelector.addGoal(9, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		// One that a command made has no history.
		if (form == null) setForm(Forms.any(getUUID().getLeastSignificantBits()));
		if (!armed) {
			armed = true;
			BeastTricks.teach(this, goalSelector);
		}
		if (rearsFor > 0 && --rearsFor == 0) entityData.set(REARS, false);
		if (isInWater() && getTarget() != null) {
			double way = getTarget().getY() - getY();
			if (Math.abs(way) > 0.5) push(0, Math.signum(way) * SWIM, 0);
		}
		if (form.attack() == Attack.SECRETIONS && getTarget() != null && onGround() && tickCount % 25 == 0) BeastTricks.cloud(this, position(), getBbWidth() / 2 + 1, 120);
		super.customServerAiStep(level);
	}

	/** Rears up to do something, so that everyone sees it coming. */
	void rear(int ticks) {
		rearsFor = ticks;
		entityData.set(REARS, true);
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		level.broadcastEntityEvent(this, STRIKE);
		boolean hurt = super.doHurtTarget(level, target);
		if (hurt && target instanceof LivingEntity victim) {
			if (form.attack() == Attack.BITE || form.attack() == Attack.STING) BeastTricks.sicken(this, victim, 1);
			if (form.attack() == Attack.BLOOD) {
				heal((float) DRINK);
				level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, victim.getX(), victim.getY(0.6), victim.getZ(), 6, 0.3, 0.3, 0.3, 0.1);
			}
			if (form.stuff() == Stuff.FLAME) victim.igniteForSeconds(3);
		}
		return hurt;
	}

	@Override
	protected AABB getAttackBoundingBox(double expansion) {
		// A sting reaches over its head.
		return super.getAttackBoundingBox(expansion + (form != null && form.attack() == Attack.STING ? 1 : 0));
	}

	@Override
	public void handleEntityEvent(byte id) {
		if (id == STRIKE) strike = STRIKE_TICKS;
		else super.handleEntityEvent(id);
	}

	/** Whoever it carries hangs in front of it, low enough for a door. */
	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		return new Vec3(0, 0.1, dimensions.width() * 0.8).yRot(-yBodyRot * ((float) Math.PI / 180));
	}

	// --- What can be done to it ---------------------------------------------------------------------------------------

	@Override
	public boolean fireImmune() { return form != null && form.isFireproof() || super.fireImmune(); }

	@Override
	public boolean isSensitiveToWater() { return form != null && form.stuff().weakness() == Stuff.Weakness.WATER; }

	/** Bogeymen do not outlast the evening that a player leaves the game. */
	@Override
	public boolean shouldBeSaved() { return !entityTags().contains(NightSpawner.BOGEYMAN_TAG) && super.shouldBeSaved(); }

	/** Whoever it carries off has no say in where it goes. */
	@Override
	public LivingEntity getControllingPassenger() { return null; }

	@Override
	public boolean canBreatheUnderwater() { return true; }

	@Override
	public boolean canBeHitByProjectile() { return super.canBeHitByProjectile() && (form == null || !form.stuff().letsArrowsThrough()); }

	/** There is no poisoning a rock, and its own clouds do nothing to it. */
	@Override
	public boolean isAffectedByPotions() { return super.isAffectedByPotions() && (form == null || form.stuff() == Stuff.FLESH && !form.attack().isPoisonous()); }

	@Override
	public boolean addEffect(MobEffectInstance effect, Entity source) {
		return (isAffectedByPotions() || effect.getEffect().value().getCategory() != MobEffectCategory.HARMFUL) && super.addEffect(effect, source);
	}

	@Override
	public void makeStuckInBlock(BlockState state, Vec3 slowed) {
		if (!state.is(Blocks.COBWEB)) super.makeStuckInBlock(state, slowed);
	}

	@Override
	public boolean causeFallDamage(double distance, float modifier, DamageSource source) {
		return !(form != null && (form.flies() || form.stuff().isLoose())) && super.causeFallDamage(distance, modifier, source);
	}

	@Override
	public int getMaxHeadYRot() { return 45; }

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (form == null) return super.hurtServer(level, source, amount);
		// Rain only makes it hiss.
		if (source.is(DamageTypes.DROWN) && !isInWater()) return false;
		float effect = effectOf(source);
		if (!super.hurtServer(level, source, amount * effect)) return false;
		if (effect != 1 && source.getEntity() instanceof ServerPlayer player && level.getGameTime() - toldAt >= TELL_AGAIN) {
			toldAt = level.getGameTime();
			player.sendOverlayMessage(Component.literal(effect > 1 ? "That hurts it. It is only " + form.matter() + "." : "That does little to its " + form.matter() + "."));
		}
		ParticleOptions splinter = form.stuff() == Stuff.FLESH ? null : new BlockParticleOption(ParticleTypes.BLOCK, Remains.blockOf(form).defaultBlockState());
		if (splinter != null) level.sendParticles(splinter, getX(), getY(0.6), getZ(), effect > 1 ? 24 : 8, getBbWidth() / 3, getBbHeight() / 4, getBbWidth() / 3, 0.1);
		if (form.attack() == Attack.SECRETIONS && source.getDirectEntity() instanceof LivingEntity attacker && distanceTo(attacker) < getBbWidth() / 2 + DRIP_REACH - 1.5) {
			BeastTricks.sicken(this, attacker, 0.5);
		}
		return true;
	}

	/** How much more or less than usual this does to what it is made of. */
	private float effectOf(DamageSource source) {
		Stuff stuff = form.stuff();
		if (source.is(DamageTypeTags.IS_FIRE)) return stuff.weakness() == Stuff.Weakness.FIRE ? MELTED : 1;
		if (stuff.weakness() == Stuff.Weakness.WATER && source.getDirectEntity() instanceof AbstractThrownPotion) return BOTTLED;
		ItemStack weapon = source.getWeaponItem();
		boolean arrow = source.is(DamageTypeTags.IS_PROJECTILE);
		if (weapon != null && !arrow && !weapon.isEmpty()) {
			if (weapon.is(ItemTags.PICKAXES) && stuff.weakness() == Stuff.Weakness.PICK) return PICKED;
			if (weapon.is(Blows.CRUSHING) && (stuff.weakness() == Stuff.Weakness.MACE || stuff.isHard())) return SMASHED;
			if (weapon.is(ItemTags.PICKAXES) || weapon.is(Blows.CRUSHING)) return 1;
		}
		if (source.is(DamageTypeTags.IS_EXPLOSION)) return stuff.weakness() == Stuff.Weakness.MACE || stuff.weakness() == Stuff.Weakness.PICK ? SMASHED : 1;
		return !stuff.isHard() || source.is(DamageTypeTags.BYPASSES_ARMOR) ? 1 : arrow ? GLANCED : source.getDirectEntity() instanceof LivingEntity ? BLUNTED : 1;
	}

	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean byPlayer) {
		super.dropCustomDeathLoot(level, source, byPlayer);
		if (form != null) (form.size().isGreat() ? Remains.of(this, form) : NightLoot.of(this, form)).forEach(item -> spawnAtLocation(level, item));
	}

	/** Tells a player what they see, the first time they see it. */
	@Override
	public void showTo(ServerPlayer player) {
		if (form == null || !witnesses.add(player.getUUID())) return;
		player.sendSystemMessage(Component.literal(Telling.describe(form)).withStyle(ChatFormatting.GOLD));
	}

	// --- What it looks and sounds like --------------------------------------------------------------------------------

	@Override
	public void aiStep() {
		super.aiStep();
		if (!level().isClientSide()) return;
		if (strike > 0) strike--;
		rearingBefore = rearing;
		rearing = Math.clamp(rearing + (entityData.get(REARS) ? 0.15F : -0.1F), 0, 1);
		aloftBefore = aloft;
		aloft = Math.clamp(aloft + (form != null && form.flies() && !onGround() && !isInWater() ? 0.15F : -0.1F), 0, 1);
		if (form == null || random.nextInt(3) != 0) return;
		ParticleOptions haze = switch (form.stuff()) {
			case FLAME -> ParticleTypes.FLAME;
			case STEAM -> form.isShadow() ? ParticleTypes.SMOKE : ParticleTypes.CLOUD;
			case ASH -> ParticleTypes.ASH;
			case WATER -> ParticleTypes.DRIPPING_WATER;
			case ICE, SNOW -> ParticleTypes.SNOWFLAKE;
			default -> form.attack() == Attack.SECRETIONS ? BeastTricks.haze(form, 1) : null;
		};
		if (haze != null) level().addParticle(haze, getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0.01, 0);
	}

	/** 1 when it has just begun to strike, 0 once it is done. */
	public float strike(float partial) { return strike == 0 ? 0 : (strike - partial) / STRIKE_TICKS; }
	/** 0 to 1. */
	public float rearing(float partial) { return rearingBefore + (rearing - rearingBefore) * partial; }
	/** 1 while it flies. */
	public float aloft(float partial) { return aloftBefore + (aloft - aloftBefore) * partial; }

	private record Voice(SoundEvent call, SoundEvent hurt, SoundEvent death, float pitch) {}

	private static Voice voiceOf(Shape shape) {
		return switch (shape) {
			case HUMANOID -> new Voice(SoundEvents.PIGLIN_BRUTE_AMBIENT, SoundEvents.PIGLIN_BRUTE_HURT, SoundEvents.PIGLIN_BRUTE_DEATH, 0.5F);
			case QUADRUPED -> new Voice(SoundEvents.RAVAGER_AMBIENT, SoundEvents.RAVAGER_HURT, SoundEvents.RAVAGER_DEATH, 0.8F);
			case LIZARD, SNAIL -> new Voice(SoundEvents.HOGLIN_AMBIENT, SoundEvents.HOGLIN_HURT, SoundEvents.HOGLIN_DEATH, 0.5F);
			case THEROPOD -> new Voice(SoundEvents.ENDER_DRAGON_AMBIENT, SoundEvents.ENDER_DRAGON_HURT, SoundEvents.RAVAGER_DEATH, 0.9F);
			case BIRD -> new Voice(SoundEvents.PHANTOM_AMBIENT, SoundEvents.PHANTOM_HURT, SoundEvents.PHANTOM_DEATH, 0.5F);
			case SERPENT, WORM -> new Voice(SoundEvents.SILVERFISH_AMBIENT, SoundEvents.SILVERFISH_HURT, SoundEvents.SILVERFISH_DEATH, 0.4F);
			case FROG -> new Voice(SoundEvents.FROG_AMBIENT, SoundEvents.FROG_HURT, SoundEvents.FROG_DEATH, 0.4F);
			case SPIDER, SCORPION, CRAB -> new Voice(SoundEvents.SPIDER_AMBIENT, SoundEvents.SPIDER_HURT, SoundEvents.SPIDER_DEATH, 0.5F);
			case INSECT -> new Voice(SoundEvents.ENDERMITE_AMBIENT, SoundEvents.ENDERMITE_HURT, SoundEvents.ENDERMITE_DEATH, 0.4F);
			case TENTACLED -> new Voice(SoundEvents.ELDER_GUARDIAN_AMBIENT, SoundEvents.ELDER_GUARDIAN_HURT, SoundEvents.ELDER_GUARDIAN_DEATH, 0.9F);
			case BLOB -> new Voice(SoundEvents.SLIME_SQUISH, SoundEvents.SLIME_HURT, SoundEvents.SLIME_DEATH, 0.4F);
		};
	}

	@Override
	protected SoundEvent getAmbientSound() { return form == null ? null : voiceOf(form.shape()).call(); }

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		if (form == null) return super.getHurtSound(source);
		return switch (form.stuff()) {
			case METAL -> SoundEvents.IRON_GOLEM_HURT;
			case GEM, GLASS, ICE -> SoundEvents.IRON_GOLEM_DAMAGE;
			case STONE, SALT, COAL, AMBER, CORAL -> SoundEvents.SHULKER_HURT_CLOSED;
			default -> voiceOf(form.shape()).hurt();
		};
	}

	@Override
	protected SoundEvent getDeathSound() { return form == null ? super.getDeathSound() : voiceOf(form.shape()).death(); }

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) { playSound(SoundEvents.RAVAGER_STEP, 0.3F, getVoicePitch()); }

	@Override
	protected void playAttackSound() { playSound(SoundEvents.RAVAGER_ATTACK, 1, getVoicePitch()); }

	@Override
	protected float getSoundVolume() { return form == null || form.size().isGreat() ? 1.6F : 0.8F; }

	@Override
	public float getVoicePitch() {
		// Each has a voice of its own.
		return form == null ? 1 : voiceOf(form.shape()).pitch() * (form.size().isGreat() ? 1 : form.size() == Form.Size.SMALL ? 2.4F : 1.5F) * (0.8F + 0.4F * (form.twist() % 100) / 100) + (random.nextFloat() - 0.5F) * 0.05F;
	}
}
