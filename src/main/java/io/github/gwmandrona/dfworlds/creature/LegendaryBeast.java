package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.monster.Move;
import io.github.gwmandrona.dfworlds.monster.Poser;
import io.github.gwmandrona.dfworlds.smithing.Blows;
import io.github.gwmandrona.dfworlds.smithing.Metals;
import io.github.gwmandrona.dfworlds.hunt.Wounds;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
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
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** A dragon, hydra, roc, bronze colossus, giant, cyclops, ettin or minotaur. Its {@link Breed} decides on its body and its ways. */
public final class LegendaryBeast extends Monster implements Marvel {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, CreatureData.id("legendary_beast"));
	public static final EntityType<LegendaryBeast> TYPE = EntityType.Builder.<LegendaryBeast>of(LegendaryBeast::new, MobCategory.MONSTER).sized(2, 3)
		.clientTrackingRange(12).notInPeaceful().noLootTable().build(KEY);

	/** The name of its breed. The twist beside it decides on colors and small things. */
	private static final EntityDataAccessor<String> BREED = SynchedEntityData.defineId(LegendaryBeast.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Integer> TWIST = SynchedEntityData.defineId(LegendaryBeast.class, EntityDataSerializers.INT);
	/** The move it is making, as its place in the list of moves, or -1. */
	private static final EntityDataAccessor<Integer> MOVE = SynchedEntityData.defineId(LegendaryBeast.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> BLIND = SynchedEntityData.defineId(LegendaryBeast.class, EntityDataSerializers.BOOLEAN);

	private static final byte STRIKE = 4;
	/** What bronze does to a blade, and a mace to bronze. */
	private static final float BLUNTED = 0.6F, SMASHED = 1.6F;
	/** What a minotaur suffers that has run into a wall. */
	private static final float DAZED = 1.5F;
	private static final int TELL_AGAIN = 200;
	/** A hydra heals once nobody has hurt it for five seconds, two hearts each second. */
	private static final int HEALS_AFTER = 100, HEALS_EVERY = 10;
	private static final float HEALS = 2;
	/** How high up the eye of a cyclops begins, how long it cannot see, and how long nobody hits it again. */
	private static final double EYE = 0.76;
	private static final int BLIND_TICKS = 100, WARY_TICKS = 200;
	private static final double SWIM = 0.03;

	private Breed breed;
	private boolean armed;
	private long toldAt = -TELL_AGAIN;
	private long hurtAt;
	private int blindFor, waryFor;
	private int dazedFor;
	/** When it may make its next move. A plain blow never waits for this. */
	long nextMoveAt;
	/** Damage taken since it picked someone up. */
	private float hurtWhileCarrying;
	private final Set<UUID> witnesses = new HashSet<>();

	/** Only for drawing it. */
	private int blow = -1, blows, moveTime, moveSeen = -1;
	private float aloft, aloftBefore, heads = 7, headsBefore = 7, dim, dimBefore, glance, glanceBefore, glanceTo;

	private LegendaryBeast(EntityType<LegendaryBeast> type, Level level) {
		super(type, level);
		xpReward = 50;
		setPathfindingMalus(PathType.WATER, 0);
	}

	static void init() {
		Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE);
		FabricDefaultAttributeRegistry.register(TYPE, attributes());
	}

	private static AttributeSupplier.Builder attributes() {
		return createMonsterAttributes().add(Attributes.MAX_HEALTH, 200).add(Attributes.ATTACK_DAMAGE, 12).add(Attributes.MOVEMENT_SPEED, 0.3)
			.add(Attributes.KNOCKBACK_RESISTANCE, 0.9).add(Attributes.ATTACK_KNOCKBACK, 1.2).add(Attributes.FOLLOW_RANGE, 36).add(Attributes.STEP_HEIGHT, 1.1);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(BREED, "");
		data.define(TWIST, 0);
		data.define(MOVE, -1);
		data.define(BLIND, false);
	}

	/** What it is, or null as long as a client has not been told. */
	public Breed breed() { return breed; }
	public int twist() { return entityData.get(TWIST); }

	/** Makes it one of these, with the strength that goes with it. */
	public void setBreed(Breed breed, int twist) {
		boolean isNew = this.breed == null;
		float share = getHealth() / getMaxHealth();
		entityData.set(TWIST, twist);
		entityData.set(BREED, breed.name());
		this.breed = breed;
		refreshDimensions();
		set(Attributes.MAX_HEALTH, breed.health());
		set(Attributes.ATTACK_DAMAGE, breed.damage());
		set(Attributes.MOVEMENT_SPEED, breed.pace());
		set(Attributes.ATTACK_KNOCKBACK, breed == Breed.HYDRA ? 0.3 : breed == Breed.COLOSSUS || breed == Breed.GIANT ? 2 : 1.2);
		setHealth(isNew ? getMaxHealth() : share * getMaxHealth());
	}

	private void set(Holder<Attribute> attribute, double value) { getAttribute(attribute).setBaseValue(value); }

	private static Optional<Breed> read(String name) {
		try {
			return Optional.of(Breed.valueOf(name));
		} catch (IllegalArgumentException e) {
			return Optional.empty();
		}
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> accessor) {
		super.onSyncedDataUpdated(accessor);
		if (BREED.equals(accessor) && level().isClientSide()) {
			read(entityData.get(BREED)).ifPresent(told -> {
				breed = told;
				refreshDimensions();
			});
		}
	}

	@Override
	protected EntityDimensions getDefaultDimensions(Pose pose) {
		// Minecraft asks before the constructor is through.
		return breed == null ? super.getDefaultDimensions(pose)
			: EntityDimensions.scalable((float) breed.width(), (float) breed.height()).withEyeHeight((float) breed.height() * 0.85F);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		if (breed != null) output.putString("Breed", breed.name());
		output.putInt("Twist", twist());
		output.store("Witnesses", UUIDUtil.CODEC.listOf(), List.copyOf(witnesses));
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		read(input.getStringOr("Breed", "")).ifPresent(saved -> {
			float health = getHealth();
			setBreed(saved, input.getIntOr("Twist", 0));
			setHealth(health);
		});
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
		// One that a command made without saying more.
		if (breed == null) setBreed(Breed.values()[random.nextInt(Breed.values().length)], random.nextInt(1 << 30));
		if (!armed) {
			armed = true;
			MonsterMoves.teach(this, goalSelector);
		}
		if (blindFor > 0 && --blindFor == 0) entityData.set(BLIND, false);
		if (waryFor > 0) waryFor--;
		if (isInWater() && getTarget() != null) {
			double way = getTarget().getY() - getY();
			if (Math.abs(way) > 0.5) push(0, Math.signum(way) * SWIM, 0);
		}
		if (breed == Breed.HYDRA && !Wounds.isReeling(this) && tickCount % HEALS_EVERY == 0 && level.getGameTime() - hurtAt > HEALS_AFTER && getHealth() < getMaxHealth()) {
			int before = headsLeft();
			heal(HEALS);
			if (headsLeft() > before) playSound(SoundEvents.HOGLIN_ANGRY, 1.5F, 0.7F);
		}
		super.customServerAiStep(level);
	}

	/** Shows everyone what it is about to do, or with null that it is done. */
	void begin(Move move) { entityData.set(MOVE, move == null ? -1 : move.ordinal()); }

	Move move() { return entityData.get(MOVE) < 0 ? null : Move.values()[entityData.get(MOVE)]; }

	/** Begins a plain blow, which lands a little later. */
	void swing() {
		level().broadcastEntityEvent(this, STRIKE);
		Wounds.struck(this);
	}

	int headsLeft() { return breed.headsLeft(getHealth() / getMaxHealth()); }

	boolean isBlind() { return blindFor > 0; }

	boolean isDazed() { return dazedFor > 0; }

	/** @param ticks 0 when it has come to its senses */
	void daze(int ticks) { dazedFor = ticks; }

	/** Where its mouth is, as far as that matters for a stream of fire. It never sticks through a wall. */
	Vec3 mouth(Vec3 aim) {
		Vec3 eye = getEyePosition();
		Vec3 mouth = eye.add(aim.scale(breed == Breed.DRAGON ? 4.2 : getBbWidth() / 2)).add(0, breed == Breed.DRAGON ? 0.4 : 0, 0);
		return level().clip(new ClipContext(eye, mouth, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getLocation();
	}

	@Override
	public void handleEntityEvent(byte id) {
		if (id == STRIKE) {
			blow = 0;
			blows++;
		} else {
			super.handleEntityEvent(id);
		}
	}

	// --- Carrying people off ------------------------------------------------------------------------------------------

	/** Whoever it carries has no say in where it flies. */
	@Override
	public LivingEntity getControllingPassenger() { return null; }

	/** The game would save it with the player who hangs from its claws, and take it out of the world when they leave. */
	@Override
	public boolean hasExactlyOnePlayerPassenger() { return false; }

	@Override
	protected void positionRider(Entity rider, MoveFunction move) { move.accept(rider, getX(), getY() - rider.getBbHeight() * 0.8, getZ()); }

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity rider) { return rider.position(); }

	@Override
	protected void addPassenger(Entity rider) {
		super.addPassenger(rider);
		hurtWhileCarrying = 0;
	}

	float hurtWhileCarrying() { return hurtWhileCarrying; }

	// --- What can be done to it ---------------------------------------------------------------------------------------

	@Override
	public boolean fireImmune() { return breed == Breed.DRAGON || breed == Breed.COLOSSUS || super.fireImmune(); }

	@Override
	public boolean canBreatheUnderwater() { return breed == Breed.COLOSSUS || breed == Breed.HYDRA || super.canBreatheUnderwater(); }

	/** There is no poisoning bronze. */
	@Override
	public boolean isAffectedByPotions() { return breed != Breed.COLOSSUS && super.isAffectedByPotions(); }

	@Override
	public boolean addEffect(MobEffectInstance effect, Entity source) {
		return (isAffectedByPotions() || effect.getEffect().value().getCategory() != MobEffectCategory.HARMFUL) && super.addEffect(effect, source);
	}

	@Override
	public boolean causeFallDamage(double distance, float modifier, DamageSource source) { return breed != Breed.ROC && super.causeFallDamage(distance, modifier, source); }

	@Override
	public int getMaxHeadYRot() { return 50; }

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (breed == null) return super.hurtServer(level, source, amount);
		boolean arrow = source.is(DamageTypeTags.IS_PROJECTILE);
		float effect = 1;
		if (breed == Breed.COLOSSUS) {
			if (arrow) {
				playSound(SoundEvents.ANVIL_LAND, 0.4F, 1.8F);
				tell(level, source, "It glances off.");
				return false;
			}
			ItemStack weapon = source.getWeaponItem();
			if (weapon != null && weapon.is(Blows.CRUSHING) || source.is(DamageTypeTags.IS_EXPLOSION)) effect = SMASHED;
			else if (source.getDirectEntity() instanceof LivingEntity) effect = BLUNTED;
		}
		if (isDazed()) effect *= DAZED;
		if (!super.hurtServer(level, source, amount * effect)) return false;
		hurtAt = level.getGameTime();
		hurtWhileCarrying += amount;
		if (breed == Breed.COLOSSUS) {
			tell(level, source, effect > 1 ? "The bronze cracks." : "That hardly dents the bronze.");
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Metals.BRONZE_BLOCK.defaultBlockState()),
				getX(), getY(0.6), getZ(), effect > 1 ? 24 : 6, getBbWidth() / 3, getBbHeight() / 4, getBbWidth() / 3, 0.1);
		}
		if (breed == Breed.CYCLOPS && arrow && waryFor == 0 && source.getDirectEntity() != null && hitsEye(source.getDirectEntity())) {
			blindFor = BLIND_TICKS;
			waryFor = BLIND_TICKS + WARY_TICKS;
			entityData.set(BLIND, true);
			playSound(SoundEvents.RAVAGER_ROAR, 2, 0.6F);
			toldAt = 0;
			tell(level, source, "Right in the eye. It cannot see.");
		}
		return true;
	}

	/** True for what comes from the front, at the height of its face. */
	private boolean hitsEye(Entity arrow) {
		Vec3 ahead = Vec3.directionFromRotation(0, getYHeadRot());
		return arrow.getY() > getY() + getBbHeight() * EYE && arrow.getDeltaMovement().multiply(1, 0, 1).normalize().dot(ahead) < -0.3;
	}

	private void tell(ServerLevel level, DamageSource source, String what) {
		if (!(source.getEntity() instanceof ServerPlayer player) || level.getGameTime() - toldAt < TELL_AGAIN) return;
		toldAt = level.getGameTime();
		player.sendOverlayMessage(Component.literal(what));
	}

	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean byPlayer) {
		super.dropCustomDeathLoot(level, source, byPlayer);
		if (breed != null) Remains.of(this, breed, twist()).forEach(item -> spawnAtLocation(level, item));
	}

	@Override
	public void showTo(ServerPlayer player) {
		if (breed == null || !witnesses.add(player.getUUID())) return;
		player.sendSystemMessage(Component.literal(breed.describe(twist())).withStyle(ChatFormatting.GOLD));
	}

	// --- What it looks and sounds like --------------------------------------------------------------------------------

	@Override
	public void aiStep() {
		super.aiStep();
		if (!level().isClientSide() || breed == null) return;
		if (blow >= 0 && ++blow > Poser.BLOW) blow = -1;
		int move = entityData.get(MOVE);
		moveTime = move == moveSeen ? moveTime + 1 : 0;
		moveSeen = move;
		aloftBefore = aloft;
		aloft = Math.clamp(aloft + (breed == Breed.ROC && !onGround() && !isInWater() ? 0.12F : -0.1F), 0, 1);
		headsBefore = heads;
		heads += Math.clamp(headsLeft() - heads, -0.08F, 0.05F);
		dimBefore = dim;
		dim = Math.clamp(dim + (entityData.get(BLIND) ? 0.12F : -0.1F), 0, 1);
		glanceBefore = glance;
		if (breed == Breed.ETTIN && tickCount % 10 == 0) glanceTo = lookForOthers();
		glance += Math.clamp(glanceTo - glance, -0.12F, 0.12F);
		if (breed == Breed.DRAGON && random.nextInt(4) == 0 && deathTime == 0 && move < 0) {
			// Its head is far above and before the box that can be hit.
			Vec3 nose = getEyePosition().add(Vec3.directionFromRotation(0, yHeadRot).scale(4)).add(0, 2.3, 0);
			level().addParticle(ParticleTypes.SMOKE, nose.x, nose.y, nose.z, 0, 0.02, 0);
		}
		if (move == Move.CHARGE.ordinal() && onGround()) {
			BlockState ground = level().getBlockState(getBlockPosBelowThatAffectsMyMovement());
			if (!ground.isAir()) level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), getRandomX(0.5), getY() + 0.1, getRandomZ(0.5), 0, 0.2, 0);
		}
	}

	/** The second head of an ettin watches whoever the first one does not. */
	private float lookForOthers() {
		return level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(12), other -> other != this && other.isAlive() && !(other instanceof Monster)).stream()
			.map(other -> Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(other.getZ() - getZ(), other.getX() - getX())) - 90 - yBodyRot))
			.filter(angle -> Math.abs(angle) < 100 && Math.abs(Mth.wrapDegrees(angle - (yHeadRot - yBodyRot))) > 15)
			.min(Comparator.comparingDouble(Math::abs)).map(angle -> Math.clamp(angle, -60, 60) * Mth.DEG_TO_RAD)
			.orElse(Mth.wrapDegrees(yHeadRot - yBodyRot) * Mth.DEG_TO_RAD);
	}

	/** How to draw it now. */
	public Poser.State pose(float partial, float age, float walked, float speed, float yaw, float pitch) {
		return new Poser.State(age, walked, speed, yaw, breed == Breed.ETTIN ? Mth.lerp(partial, glanceBefore, glance) : yaw, pitch, blow < 0 ? -1 : blow + partial, blows, move(),
			moveSeen < 0 ? 0 : moveTime + partial, Mth.lerp(partial, aloftBefore, aloft), Mth.lerp(partial, headsBefore, heads), Mth.lerp(partial, dimBefore, dim), deathTime == 0);
	}

	private record Voice(SoundEvent call, SoundEvent hurt, SoundEvent death, SoundEvent blow, SoundEvent step, float pitch) {}

	private static Voice voiceOf(Breed breed) {
		return switch (breed) {
			case DRAGON -> new Voice(SoundEvents.ENDER_DRAGON_AMBIENT, SoundEvents.ENDER_DRAGON_HURT, SoundEvents.RAVAGER_DEATH, SoundEvents.RAVAGER_ATTACK, SoundEvents.RAVAGER_STEP, 0.8F);
			case HYDRA -> new Voice(SoundEvents.HOGLIN_ANGRY, SoundEvents.HOGLIN_HURT, SoundEvents.HOGLIN_DEATH, SoundEvents.EVOKER_FANGS_ATTACK, SoundEvents.RAVAGER_STEP, 0.6F);
			case ROC -> new Voice(SoundEvents.PHANTOM_AMBIENT, SoundEvents.PHANTOM_HURT, SoundEvents.PHANTOM_DEATH, SoundEvents.PHANTOM_BITE, SoundEvents.PARROT_STEP, 0.45F);
			case COLOSSUS -> new Voice(SoundEvents.IRON_GOLEM_REPAIR, SoundEvents.IRON_GOLEM_HURT, SoundEvents.IRON_GOLEM_DEATH, SoundEvents.IRON_GOLEM_ATTACK, SoundEvents.IRON_GOLEM_STEP, 0.55F);
			case GIANT -> new Voice(SoundEvents.PIGLIN_BRUTE_AMBIENT, SoundEvents.PIGLIN_BRUTE_HURT, SoundEvents.PIGLIN_BRUTE_DEATH, SoundEvents.RAVAGER_ATTACK, SoundEvents.RAVAGER_STEP, 0.45F);
			case CYCLOPS -> new Voice(SoundEvents.ZOGLIN_AMBIENT, SoundEvents.ZOGLIN_HURT, SoundEvents.ZOGLIN_DEATH, SoundEvents.RAVAGER_ATTACK, SoundEvents.RAVAGER_STEP, 0.45F);
			case ETTIN -> new Voice(SoundEvents.PILLAGER_AMBIENT, SoundEvents.VINDICATOR_HURT, SoundEvents.VINDICATOR_DEATH, SoundEvents.RAVAGER_ATTACK, SoundEvents.RAVAGER_STEP, 0.45F);
			case MINOTAUR -> new Voice(SoundEvents.RAVAGER_AMBIENT, SoundEvents.RAVAGER_HURT, SoundEvents.RAVAGER_DEATH, SoundEvents.RAVAGER_ATTACK, SoundEvents.HOGLIN_STEP, 0.7F);
		};
	}

	@Override
	protected SoundEvent getAmbientSound() { return breed == null ? null : voiceOf(breed).call(); }
	@Override
	protected SoundEvent getHurtSound(DamageSource source) { return breed == null ? super.getHurtSound(source) : voiceOf(breed).hurt(); }
	@Override
	protected SoundEvent getDeathSound() { return breed == null ? super.getDeathSound() : voiceOf(breed).death(); }
	@Override
	protected void playStepSound(BlockPos pos, BlockState state) { if (breed != null) playSound(voiceOf(breed).step(), 0.5F, getVoicePitch()); }
	@Override
	protected void playAttackSound() { if (breed != null) playSound(voiceOf(breed).blow(), 1, getVoicePitch()); }
	@Override
	protected float getSoundVolume() { return 1.8F; }
	@Override
	public float getVoicePitch() {
		// Each has a voice of its own.
		return breed == null ? 1 : voiceOf(breed).pitch() * (0.9F + 0.2F * (twist() % 100) / 100) + (random.nextFloat() - 0.5F) * 0.05F;
	}
}
