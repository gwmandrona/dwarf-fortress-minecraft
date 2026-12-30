package io.github.gwmandrona.dfworlds.alchemy;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** What the {@link Virtue}s do to those who have them in their blood. Each is a status effect of its own, one for its good side and one for its bad side. */
public final class Powers {
	private static final Map<Virtue, Holder<MobEffect>> BOONS = new EnumMap<>(Virtue.class), BANES = new EnumMap<>(Virtue.class);
	private static final double FLAME_LEAPS = 3, SPARK_LEAPS = 4.5, COLD = 3.5, BURST = 4;
	/** For the hits of a furious one: so many count, and they are forgotten after so many ticks. */
	private static final int MOST_HITS = 5, CALM = 100;
	private static final Identifier RAGE = id("fury_hits");

	private record Streak(int hits, long last) {}

	/** Who did it to them, so that a death counts for whoever caused it. */
	private static final Map<LivingEntity, UUID> BLAME = new WeakHashMap<>();
	private static final Map<LivingEntity, Vec3> STOOD = new WeakHashMap<>();
	private static final Map<LivingEntity, Streak> STREAKS = new WeakHashMap<>();
	private static final Map<LivingEntity, Integer> SPARKS = new WeakHashMap<>();
	/** True while something in here does damage, which must not set off more of it. */
	private static boolean busy;

	private static final class Power extends MobEffect {
		private final Virtue virtue;
		private final boolean kind;

		private Power(Virtue virtue, boolean kind, int color) {
			super(kind ? MobEffectCategory.BENEFICIAL : MobEffectCategory.HARMFUL, color);
			this.virtue = virtue;
			this.kind = kind;
		}

		private Power with(Holder<Attribute> attribute, double amount, Operation how) {
			addAttributeModifier(attribute, id((kind ? "boon_" : "bane_") + virtue.name().toLowerCase(Locale.ROOT)), amount, how);
			return this;
		}

		@Override
		public boolean shouldApplyEffectTickThisTick(int left, int amplifier) {
			int every = kind ? switch (virtue) {
				case MENDING -> Math.max(10, 50 / (amplifier + 1));
				case FROST -> 2;
				case TIDE -> 10;
				default -> 20;
			} : switch (virtue) {
				case LIFTING -> 5;
				case SHADE, BLOOD -> 10;
				default -> 20;
			};
			return left % every == 0;
		}

		@Override
		public boolean applyEffectTick(ServerLevel level, LivingEntity who, int amplifier) {
			if (kind) help(level, who, virtue, amplifier + 1);
			else harm(level, who, virtue, amplifier + 1);
			return true;
		}
	}

	private Powers() {}

	static void init() {
		for (Virtue virtue : Virtue.values()) {
			String name = virtue.name().toLowerCase(Locale.ROOT);
			BOONS.put(virtue, Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, id(name), boon(virtue)));
			BANES.put(virtue, Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, id(name + "_bane"), bane(virtue)));
		}
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> !(source.is(DamageTypeTags.IS_FIRE) && level(victim, Virtue.EMBER, true) > 0));
		ServerLivingEntityEvents.ALLOW_DEATH.register(Powers::mayDie);
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (busy || !(victim.level() instanceof ServerLevel level)) return;
			Brewing.hurt(victim);
			if (!blocked && taken > 0) hit(level, victim, source, taken);
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			int doom = level(victim, Virtue.GRAVE, false);
			if (doom > 0 && victim.level() instanceof ServerLevel level) burst(level, victim, doom);
		});
	}

	private static Power boon(Virtue virtue) {
		Power power = new Power(virtue, true, color(virtue));
		return switch (virtue) {
			case LIFTING -> power.with(Attributes.GRAVITY, -0.2, Operation.ADD_MULTIPLIED_TOTAL).with(Attributes.JUMP_STRENGTH, 0.06, Operation.ADD_VALUE).with(Attributes.SAFE_FALL_DISTANCE, 7, Operation.ADD_VALUE);
			case STONE -> power.with(Attributes.ARMOR, 4, Operation.ADD_VALUE).with(Attributes.ARMOR_TOUGHNESS, 2, Operation.ADD_VALUE).with(Attributes.KNOCKBACK_RESISTANCE, 0.34, Operation.ADD_VALUE)
				.with(Attributes.MOVEMENT_SPEED, -0.08, Operation.ADD_MULTIPLIED_TOTAL);
			case FURY -> power.with(Attributes.ATTACK_SPEED, 0.06, Operation.ADD_MULTIPLIED_TOTAL);
			case TIDE -> power.with(Attributes.WATER_MOVEMENT_EFFICIENCY, 0.3, Operation.ADD_VALUE).with(Attributes.SUBMERGED_MINING_SPEED, 0.4, Operation.ADD_VALUE);
			default -> power;
		};
	}

	private static Power bane(Virtue virtue) {
		Power power = new Power(virtue, false, color(virtue));
		return switch (virtue) {
			case MENDING -> power.with(Attributes.ATTACK_DAMAGE, -0.15, Operation.ADD_MULTIPLIED_TOTAL).with(Attributes.MAX_HEALTH, -0.1, Operation.ADD_MULTIPLIED_TOTAL);
			case STONE -> power.with(Attributes.MOVEMENT_SPEED, -1, Operation.ADD_MULTIPLIED_TOTAL).with(Attributes.FLYING_SPEED, -1, Operation.ADD_MULTIPLIED_TOTAL).with(Attributes.JUMP_STRENGTH, -1, Operation.ADD_MULTIPLIED_TOTAL)
				.with(Attributes.KNOCKBACK_RESISTANCE, 1, Operation.ADD_VALUE);
			case SHADE -> power.with(Attributes.FOLLOW_RANGE, -0.9, Operation.ADD_MULTIPLIED_TOTAL);
			case SIGHT -> power.with(Attributes.ARMOR, -4, Operation.ADD_VALUE);
			case FROST -> power.with(Attributes.MOVEMENT_SPEED, -0.2, Operation.ADD_MULTIPLIED_TOTAL);
			default -> power;
		};
	}

	private static int color(Virtue virtue) {
		return switch (virtue) {
			case MENDING -> 0xE87A9A;
			case LIFTING -> 0xC8E4F4;
			case STONE -> 0x8C8C94;
			case EMBER -> 0xF08030;
			case BLOOD -> 0xA01C28;
			case SHADE -> 0x4A4668;
			case FURY -> 0xD84830;
			case STORM -> 0x7CB8F8;
			case SIGHT -> 0xE8C850;
			case TIDE -> 0x3A78C8;
			case FROST -> 0xA8E8F0;
			case GRAVE -> 0x6CA878;
		};
	}

	private static Identifier id(String path) { return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path); }

	public static Holder<MobEffect> effect(Virtue virtue, boolean kind) { return (kind ? BOONS : BANES).get(virtue); }

	/** From 1, or 0 if they do not have it. */
	public static int level(LivingEntity who, Virtue virtue, boolean kind) {
		MobEffectInstance now = who.getEffect(effect(virtue, kind));
		return now == null ? 0 : now.getAmplifier() + 1;
	}

	/** Good ones that somebody has now, what ends first at the front. */
	static List<Virtue> boonsOf(LivingEntity who) {
		List<Virtue> all = new ArrayList<>(List.of(Virtue.values()));
		all.removeIf(v -> level(who, v, true) == 0);
		all.sort(Comparator.comparingInt(v -> who.getEffect(effect(v, true)).getDuration()));
		return all;
	}

	/** The share of the usual distance at which others notice somebody. */
	public static double visibility(LivingEntity who) {
		int level = level(who, Virtue.SHADE, true);
		return level == 0 ? 1 : Math.max(0.1, 0.65 - 0.15 * level);
	}

	/** True for those who no longer know their friends. */
	public static boolean isMad(LivingEntity who) { return level(who, Virtue.FURY, false) > 0; }

	static void blame(LivingEntity victim, LivingEntity culprit) {
		if (culprit == null) BLAME.remove(victim);
		else BLAME.put(victim, culprit.getUUID());
	}

	private static LivingEntity culprit(ServerLevel level, LivingEntity victim) {
		UUID id = BLAME.get(victim);
		return id != null && level.getEntity(id) instanceof LivingEntity culprit ? culprit : null;
	}

	/** Damage that comes out of a brew. */
	static void hurt(ServerLevel level, LivingEntity victim, LivingEntity culprit, float amount) {
		boolean before = busy;
		busy = true;
		try {
			// Bleeding must not keep somebody safe from the next blow.
			int safe = victim.damageCooldownTime;
			victim.damageCooldownTime = 0;
			victim.hurtServer(level, culprit == null || culprit == victim ? level.damageSources().magic() : level.damageSources().indirectMagic(null, culprit), amount);
			victim.damageCooldownTime = safe;
		} finally {
			busy = before;
		}
	}

	private static void show(ServerLevel level, ParticleOptions what, LivingEntity where, int count) {
		level.sendParticles(what, where.getX(), where.getY(0.5), where.getZ(), count, where.getBbWidth() / 2, where.getBbHeight() / 3, where.getBbWidth() / 2, 0.02);
	}

	/** Others close by who are no friends of whoever is to blame, the nearest first. */
	private static List<LivingEntity> around(ServerLevel level, LivingEntity middle, LivingEntity culprit, double reach) {
		return level.getEntitiesOfClass(LivingEntity.class, middle.getBoundingBox().inflate(reach), other -> other != middle && other != culprit && other.isAlive() && Brewing.isFairGame(culprit, other)).stream()
			.sorted(Comparator.comparingDouble(middle::distanceToSqr)).toList();
	}

	private static void help(ServerLevel level, LivingEntity who, Virtue virtue, int strength) {
		switch (virtue) {
			case MENDING -> who.heal(1);
			case TIDE -> who.setAirSupply(who.getMaxAirSupply());
			case EMBER -> who.clearFire();
			case FROST -> {
				freezeWater(level, who);
				if (who.tickCount % 20 == 0) {
					for (LivingEntity near : around(level, who, who, COLD)) {
						if (near instanceof Enemy) near.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, strength - 1, false, true), who);
					}
				}
			}
			case FURY -> {
				Streak streak = STREAKS.get(who);
				if (streak != null && level.getGameTime() - streak.last > CALM) calm(who);
			}
			default -> { }
		}
	}

	private static void calm(LivingEntity who) {
		STREAKS.remove(who);
		if (who.getAttribute(Attributes.ATTACK_DAMAGE) != null) who.getAttribute(Attributes.ATTACK_DAMAGE).removeModifier(RAGE);
	}

	/** The same ice that melts by itself as under enchanted boots. */
	private static void freezeWater(ServerLevel level, LivingEntity who) {
		if (who.isInWater() || who.isShiftKeyDown()) return;
		BlockPos under = BlockPos.containing(who.getX(), who.getY() - 0.2, who.getZ());
		for (BlockPos pos : BlockPos.betweenClosed(under.offset(-2, 0, -2), under.offset(2, 0, 2))) {
			if (pos.distSqr(under) <= 5 && level.getBlockState(pos).is(Blocks.WATER) && level.getFluidState(pos).isSource() && level.isEmptyBlock(pos.above())
				&& level.isUnobstructed(Blocks.FROSTED_ICE.defaultBlockState(), pos, net.minecraft.world.phys.shapes.CollisionContext.empty())) {
				level.setBlockAndUpdate(pos, Blocks.FROSTED_ICE.defaultBlockState());
				level.scheduleTick(pos.immutable(), Blocks.FROSTED_ICE, 60 + level.getRandom().nextInt(60));
			}
		}
	}

	private static void harm(ServerLevel level, LivingEntity who, Virtue virtue, int strength) {
		LivingEntity culprit = culprit(level, who);
		switch (virtue) {
			case LIFTING -> {
				who.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 8, Math.min(3, strength), true, false), culprit);
				show(level, ParticleTypes.CLOUD, who, 2);
			}
			case EMBER -> {
				who.igniteForSeconds(2);
				if (strength > 1) hurt(level, who, culprit, (strength - 1) * 0.5F);
				around(level, who, culprit, FLAME_LEAPS).stream().filter(other -> !other.isOnFire()).findFirst().ifPresent(other -> {
					other.igniteForSeconds(2 + strength);
					show(level, ParticleTypes.FLAME, other, 12);
				});
			}
			case BLOOD -> {
				Vec3 now = who.position(), before = STOOD.put(who, now);
				double steps = before == null ? 0 : Math.min(6, before.distanceTo(now));
				if (steps > 0.3) {
					hurt(level, who, culprit, (float) (steps * 0.6 * strength));
					show(level, ParticleTypes.DAMAGE_INDICATOR, who, 2);
				}
			}
			case SHADE -> {
				if (who instanceof Mob mob) mob.setTarget(null);
				else who.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 30, 0, true, false));
				show(level, ParticleTypes.SQUID_INK, who, 2);
			}
			case FURY -> {
				if (who instanceof Mob mob) {
					LivingEntity next = level.getEntitiesOfClass(Mob.class, who.getBoundingBox().inflate(10), other -> other != who && other.isAlive()).stream()
						.min(Comparator.comparingDouble(who::distanceToSqr)).orElse(null);
					if (next != null) mob.setTarget(next);
				} else {
					who.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 60, 0, true, false));
				}
				show(level, ParticleTypes.ANGRY_VILLAGER, who, 1);
			}
			case SIGHT -> who.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, true, false));
			case TIDE -> {
				if (!who.isInWater() && !who.canBreatheUnderwater()) {
					hurt(level, who, culprit, strength);
					show(level, ParticleTypes.SPLASH, who, 10);
				}
			}
			case FROST -> {
				if (who.canFreeze()) who.setTicksFrozen(Math.min(who.getTicksRequiredToFreeze() - 1, who.getTicksFrozen() + 40));
				show(level, ParticleTypes.SNOWFLAKE, who, 4);
			}
			case STORM -> show(level, ParticleTypes.ELECTRIC_SPARK, who, 4);
			case GRAVE -> show(level, ParticleTypes.SOUL, who, 1);
			default -> { }
		}
	}

	/** Somebody was hit by something other than a brew. */
	private static void hit(ServerLevel level, LivingEntity victim, DamageSource source, float taken) {
		LivingEntity attacker = source.getEntity() instanceof LivingEntity living && living != victim ? living : null;
		boolean close = attacker != null && source.getDirectEntity() == attacker;
		int storm = level(victim, Virtue.STORM, false), frost = level(victim, Virtue.FROST, false);
		if (storm > 0 && attacker != null) spark(level, victim, attacker, storm + 1, 2 + storm);
		if (frost > 0 && close) {
			hurt(level, victim, attacker, 1.5F * frost);
			show(level, ParticleTypes.SNOWFLAKE, victim, 12);
			level.playSound(null, victim.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5F, 1.6F);
		}
		if (!close) return;
		int ember = level(victim, Virtue.EMBER, true);
		if (ember > 0) attacker.igniteForSeconds(2 * ember);
		int blood = level(attacker, Virtue.BLOOD, true);
		if (blood > 0) attacker.heal(Math.min(4, taken * 0.12F * blood));
		int fury = level(attacker, Virtue.FURY, true);
		if (fury > 0) rage(level, attacker, fury);
		int hand = level(attacker, Virtue.STORM, true);
		if (hand > 0 && SPARKS.merge(attacker, 1, Integer::sum) % 3 == 0) spark(level, victim, attacker, hand + 1, 2 * hand + 1);
		ItemCoats.struck(level, attacker, victim);
	}

	private static void rage(ServerLevel level, LivingEntity attacker, int strength) {
		Streak before = STREAKS.get(attacker);
		int hits = before == null || level.getGameTime() - before.last > CALM ? 1 : Math.min(MOST_HITS, before.hits + 1);
		STREAKS.put(attacker, new Streak(hits, level.getGameTime()));
		if (attacker.getAttribute(Attributes.ATTACK_DAMAGE) != null) {
			attacker.getAttribute(Attributes.ATTACK_DAMAGE).addOrUpdateTransientModifier(new AttributeModifier(RAGE, 0.06 * hits * strength, Operation.ADD_MULTIPLIED_TOTAL));
		}
	}

	/** Lightning from one to others. */
	private static void spark(ServerLevel level, LivingEntity from, LivingEntity culprit, int most, float damage) {
		List<LivingEntity> next = around(level, from, culprit, SPARK_LEAPS);
		for (LivingEntity other : next.subList(0, Math.min(most, next.size()))) {
			Vec3 way = other.getBoundingBox().getCenter().subtract(from.getBoundingBox().getCenter());
			for (int i = 1; i <= 8; i++) {
				Vec3 at = from.getBoundingBox().getCenter().add(way.scale(i / 8.0));
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 2, 0.05, 0.05, 0.05, 0);
			}
			hurt(level, other, culprit, damage);
		}
		if (!next.isEmpty()) level.playSound(null, from.blockPosition(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.35F, 1.8F);
	}

	private static boolean mayDie(LivingEntity who, DamageSource source, float amount) {
		int again = level(who, Virtue.GRAVE, true);
		if (again == 0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !(who.level() instanceof ServerLevel level)) return true;
		who.removeEffect(effect(Virtue.GRAVE, true));
		who.setHealth(Math.max(1, who.getMaxHealth() * Math.min(1, 0.25F * again)));
		who.clearFire();
		show(level, ParticleTypes.SOUL, who, 40);
		level.playSound(null, who.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.7F, 0.7F);
		return false;
	}

	/** Whoever dies doomed takes others along, and dooms them too. */
	private static void burst(ServerLevel level, LivingEntity dead, int strength) {
		LivingEntity culprit = culprit(level, dead);
		MobEffectInstance left = dead.getEffect(effect(Virtue.GRAVE, false));
		level.sendParticles(ParticleTypes.EXPLOSION, dead.getX(), dead.getY(0.5), dead.getZ(), 3, 0.5, 0.5, 0.5, 0);
		show(level, ParticleTypes.SCULK_SOUL, dead, 25);
		level.playSound(null, dead.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6F, 1.4F);
		for (LivingEntity other : around(level, dead, culprit, BURST)) {
			if (left != null && left.getDuration() > 20 && level(other, Virtue.GRAVE, false) == 0) {
				other.addEffect(new MobEffectInstance(effect(Virtue.GRAVE, false), left.getDuration(), left.getAmplifier()), culprit);
				blame(other, culprit);
			}
			hurt(level, other, culprit, 4 * strength);
		}
	}

	/** Washes everything bad out of somebody. */
	static void cleanse(LivingEntity who) {
		BANES.values().forEach(who::removeEffect);
		who.removeEffect(MobEffects.POISON);
		who.removeEffect(MobEffects.WITHER);
	}

	/** Nobody bleeds for the way they went before they were cut. */
	static void begins(LivingEntity who, Virtue bane) {
		if (bane == Virtue.BLOOD) STOOD.put(who, who.position());
	}

	static boolean isIllusion(ServerPlayer player) { return player.isSpectator() || player.isCreative(); }
}
