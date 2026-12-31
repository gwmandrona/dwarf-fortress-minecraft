package io.github.gwmandrona.dfworlds.rune;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What runes do once they work. */
final class Workings {
	/** How far a power goes out if nobody in particular is meant, and a great word. */
	private static final double NEAR = 5, WIDE = 8;
	private static final int SECOND = 20, HALF = 10;
	private static final int GREAT = 100;

	/** A great word that goes on for a while. */
	private static final class Field {
		private final ServerLevel level;
		private final LivingEntity owner;
		private final Vec3 middle;
		private final Great word;
		private final double force;
		private final long until;

		private Field(ServerLevel level, LivingEntity owner, Great word, double force, double seconds) {
			this.level = level;
			this.owner = owner;
			middle = owner.position();
			this.word = word;
			this.force = force;
			until = level.getGameTime() + (long) (seconds * SECOND);
		}
	}

	private static final List<Field> FIELDS = new ArrayList<>();
	/** Until when somebody burns whoever hits them, and until when somebody lies in the ice. */
	private static final Map<LivingEntity, Long> CLOTHED = new WeakHashMap<>(), ASLEEP = new WeakHashMap<>();

	private Workings() {}

	static void clear() {
		FIELDS.clear();
		CLOTHED.clear();
		ASLEEP.clear();
	}

	static boolean isAsleep(LivingEntity who) { return who.level().getGameTime() < ASLEEP.getOrDefault(who, 0L); }

	/** Somebody was hit, and perhaps fire clothes them. */
	static void struck(LivingEntity victim, LivingEntity attacker) {
		if (victim.level().getGameTime() < CLOTHED.getOrDefault(victim, 0L)) attacker.igniteForSeconds(4);
	}

	// --- Friend and foe --------------------------------------------------------------------------------------------------

	static boolean isFoe(LivingEntity bearer, LivingEntity other) {
		if (other == bearer || !other.isAlive()) return false;
		if (bearer instanceof ServerPlayer player) {
			return other instanceof Mob mob && (mob.getTarget() == player || mob instanceof Enemy && !MobRoles.isAssigned(mob)) && !Companions.isCompanionOf(mob, player) && !Necromancers.isServantOf(mob, player);
		}
		return other instanceof Player player && !player.isCreative() && !player.isSpectator() && bearer instanceof Mob mob && mob.getTarget() == player || bearer instanceof Mob one && one.getTarget() == other;
	}

	private static boolean isFriend(LivingEntity bearer, LivingEntity other) { return other == bearer || bearer instanceof ServerPlayer player && (other instanceof Player || Companions.isCompanionOf(other, player)); }

	private static List<LivingEntity> foes(ServerLevel level, LivingEntity bearer, Vec3 middle, double reach) {
		return level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(middle, reach * 2, reach * 2, reach * 2), e -> isFoe(bearer, e) && e.position().closerThan(middle, reach)).stream()
			.sorted(Comparator.comparingDouble(e -> e.distanceToSqr(middle))).toList();
	}

	/** Nothing moves these, and they shake most things off sooner. */
	private static boolean isGreat(LivingEntity one) { return one.getMaxHealth() >= GREAT; }

	// --- Speaking --------------------------------------------------------------------------------------------------------

	/** @param other whom it is about, or null if it is nobody in particular */
	static void speak(ServerLevel level, LivingEntity bearer, LivingEntity other, Reading.Phrase phrase, double force) {
		level.sendParticles(ParticleTypes.ENCHANT, bearer.getX(), bearer.getY(0.6), bearer.getZ(), 25, 0.4, 0.6, 0.4, 0.6);
		play(level, bearer, SoundEvents.AMETHYST_BLOCK_CHIME, 0.8F, 1.2F);
		boolean meant = other != null && other.isAlive() && (phrase.moment() == Sense.STRIKE || phrase.moment() == Sense.WOUND);
		List<LivingEntity> targets = meant ? List.of(other) : foes(level, bearer, bearer.position(), NEAR);
		for (Reading.Voice voice : phrase.out()) targets.forEach(target -> outward(level, bearer, target, voice.power(), voice.force() * force));
		for (Reading.Voice voice : phrase.in()) inward(level, bearer, meant ? other : null, voice.power(), voice.force() * force);
		phrase.word().ifPresent(word -> great(level, bearer, meant ? other : null, word, phrase.force() * force));
	}

	private static void play(ServerLevel level, LivingEntity at, SoundEvent sound, float volume, float pitch) { level.playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch); }

	private static void burst(ServerLevel level, LivingEntity at, ParticleOptions kind, int count) { level.sendParticles(kind, at.getX(), at.getY(0.5), at.getZ(), count, at.getBbWidth() / 2 + 0.2, at.getBbHeight() / 3, at.getBbWidth() / 2 + 0.2, 0.05); }

	/** Also right after a blow, when nothing else could hurt them. */
	private static void hurt(ServerLevel level, LivingEntity bearer, LivingEntity target, double damage) {
		if (!target.isAlive() || damage <= 0) return;
		int before = target.damageCooldownTime;
		target.damageCooldownTime = 0;
		target.hurtServer(level, level.damageSources().indirectMagic(bearer, bearer), (float) damage);
		target.damageCooldownTime = before;
	}

	private static void give(LivingEntity to, Holder<MobEffect> effect, double seconds, int strength, LivingEntity from) {
		if (isGreat(to) && to != from) seconds /= 2;
		to.addEffect(new MobEffectInstance(effect, (int) (seconds * SECOND), strength, false, true, true), from);
	}

	/** Players move themselves, so they have to be told. */
	private static void move(LivingEntity who, Vec3 way) {
		who.setDeltaMovement(way);
		who.needsSync = true;
		if (who instanceof ServerPlayer player) player.connection.send(new ClientboundSetEntityMotionPacket(player));
	}

	private static Vec3 flat(Vec3 way) {
		Vec3 flat = way.multiply(1, 0, 1);
		return flat.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : flat.normalize();
	}

	private static void outward(ServerLevel level, LivingEntity bearer, LivingEntity target, Sense power, double force) {
		switch (power) {
			case FIRE -> {
				burst(level, target, ParticleTypes.FLAME, 20);
				play(level, target, SoundEvents.FIRECHARGE_USE, 0.7F, 1);
				hurt(level, bearer, target, 1 + 2 * force);
				target.igniteForSeconds((float) (3 + 2 * force));
			}
			case FROST -> {
				burst(level, target, ParticleTypes.SNOWFLAKE, 25);
				play(level, target, SoundEvents.PLAYER_HURT_FREEZE, 0.8F, 1);
				hurt(level, bearer, target, 1.5 * force);
				give(target, MobEffects.SLOWNESS, 2 + 1.5 * force, 3, bearer);
				if (target.canFreeze()) target.setTicksFrozen(Math.max(target.getTicksFrozen(), target.getTicksRequiredToFreeze() + (int) (40 * force)));
			}
			case STORM -> {
				LivingEntity from = bearer, to = target;
				List<LivingEntity> hit = new ArrayList<>();
				for (int leap = 0; leap < 2 + (int) force && to != null; leap++) {
					spark(level, from, to);
					hurt(level, bearer, to, 3 * force);
					hit.add(to);
					from = to;
					to = foes(level, bearer, from.position(), NEAR).stream().filter(e -> !hit.contains(e)).findFirst().orElse(null);
				}
			}
			case STONE -> {
				burst(level, target, ParticleTypes.CRIT, 20);
				play(level, target, SoundEvents.MACE_SMASH_GROUND, 0.7F, 1);
				give(target, MobEffects.SLOWNESS, 1 + force, 6, bearer);
				give(target, MobEffects.WEAKNESS, 3 + 2 * force, 0, bearer);
			}
			case WIND -> {
				burst(level, target, ParticleTypes.GUST, 3);
				play(level, target, SoundEvents.WIND_CHARGE_BURST.value(), 0.8F, 1);
				if (!isGreat(target)) move(target, flat(target.position().subtract(bearer.position())).scale(0.6 + 0.45 * force).add(0, 0.35 + 0.1 * force, 0));
			}
			case LIFE -> {
				burst(level, target, ParticleTypes.DAMAGE_INDICATOR, 6);
				float before = target.getHealth();
				hurt(level, bearer, target, 2.5 * force);
				bearer.heal(Math.max(0, before - target.getHealth()) / 2);
			}
			case SHADOW -> {
				burst(level, target, ParticleTypes.SQUID_INK, 12);
				give(target, MobEffects.BLINDNESS, 3 + 1.5 * force, 0, bearer);
				give(target, MobEffects.SLOWNESS, 3 + 1.5 * force, 1, bearer);
				if (target instanceof Mob mob && !isGreat(mob)) mob.setTarget(null);
			}
			default -> {
				burst(level, target, ParticleTypes.REVERSE_PORTAL, 20);
				play(level, target, SoundEvents.PLAYER_TELEPORT, 0.6F, 1.3F);
				Vec3 way = bearer.position().subtract(target.position());
				if (!isGreat(target) && way.length() > 2) move(target, flat(way).scale(Math.min(way.length() * 0.28, 1 + 0.5 * force)).add(0, 0.3, 0));
				give(target, MobEffects.SLOWNESS, 1 + force, 1, bearer);
			}
		}
	}

	private static void inward(ServerLevel level, LivingEntity bearer, LivingEntity other, Sense power, double force) {
		switch (power) {
			case FIRE -> {
				burst(level, bearer, ParticleTypes.FLAME, 25);
				play(level, bearer, SoundEvents.FIRECHARGE_USE, 0.7F, 0.8F);
				double seconds = 5 + 4 * force;
				give(bearer, MobEffects.FIRE_RESISTANCE, seconds, 0, bearer);
				CLOTHED.put(bearer, level.getGameTime() + (long) (seconds * SECOND));
				bearer.clearFire();
				if (other != null) other.igniteForSeconds(4);
			}
			case FROST -> {
				burst(level, bearer, ParticleTypes.SNOWFLAKE, 25);
				play(level, bearer, SoundEvents.BRITTLE_ICE_CRACK, 0.8F, 1.3F);
				give(bearer, MobEffects.ABSORPTION, 10 + 5 * force, Math.max(0, (int) Math.round(force * 1.2) - 1), bearer);
			}
			case STORM -> {
				burst(level, bearer, ParticleTypes.ELECTRIC_SPARK, 25);
				give(bearer, MobEffects.SPEED, 4 + 3 * force, force >= 1.4 ? 2 : 1, bearer);
				give(bearer, MobEffects.HASTE, 4 + 3 * force, 1, bearer);
			}
			case STONE -> {
				burst(level, bearer, ParticleTypes.CRIT, 20);
				play(level, bearer, SoundEvents.IRON_GOLEM_REPAIR, 0.6F, 0.7F);
				give(bearer, MobEffects.RESISTANCE, 3 + 2.5 * force, force >= 1.4 ? 1 : 0, bearer);
			}
			case WIND -> {
				burst(level, bearer, ParticleTypes.GUST, 3);
				play(level, bearer, SoundEvents.WIND_CHARGE_BURST.value(), 0.8F, 1.2F);
				move(bearer, flat(bearer.getLookAngle()).scale(0.4).add(0, Math.min(1.7, 0.75 + 0.35 * force), 0));
				give(bearer, MobEffects.SLOW_FALLING, 3 + force, 0, bearer);
			}
			case LIFE -> {
				burst(level, bearer, ParticleTypes.HEART, 5);
				bearer.heal((float) (3 * force));
			}
			case SHADOW -> {
				burst(level, bearer, ParticleTypes.SQUID_INK, 15);
				vanish(level, bearer, 3 + 2 * force);
			}
			default -> step(level, bearer, other == null ? bearer.getLookAngle() : bearer.position().subtract(other.position()), 4 + 3 * force);
		}
	}

	private static void vanish(ServerLevel level, LivingEntity bearer, double seconds) {
		give(bearer, MobEffects.INVISIBILITY, seconds, 0, bearer);
		for (Mob mob : level.getEntitiesOfClass(Mob.class, bearer.getBoundingBox().inflate(16), m -> m.getTarget() == bearer && !isGreat(m))) mob.setTarget(null);
	}

	/** Takes somebody along this way until something is in it. */
	private static void step(ServerLevel level, LivingEntity who, Vec3 way, double most) {
		Vec3 along = flat(way), from = who.position(), to = from;
		for (double far = 0.5; far <= most; far += 0.5) {
			Vec3 next = new Vec3(from.x + along.x * far, to.y, from.z + along.z * far);
			if (!isFree(level, who, next)) next = next.add(0, 1, 0);
			if (!isFree(level, who, next)) break;
			to = next;
		}
		put(level, who, to);
	}

	private static boolean isFree(ServerLevel level, LivingEntity who, Vec3 at) { return level.noCollision(who, who.getBoundingBox().move(at.subtract(who.position()))); }

	private static void put(ServerLevel level, LivingEntity who, Vec3 at) {
		burst(level, who, ParticleTypes.REVERSE_PORTAL, 25);
		who.teleportTo(at.x, at.y, at.z);
		who.fallDistance = 0;
		burst(level, who, ParticleTypes.REVERSE_PORTAL, 25);
		play(level, who, SoundEvents.PLAYER_TELEPORT, 0.7F, 1.1F);
	}

	private static void spark(ServerLevel level, LivingEntity from, LivingEntity to) {
		Vec3 start = from.getBoundingBox().getCenter(), way = to.getBoundingBox().getCenter().subtract(start);
		for (int i = 0; i <= 24; i++) {
			Vec3 at = start.add(way.scale(i / 24.0));
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 3, 0.06, 0.06, 0.06, 0.01);
		}
		burst(level, to, ParticleTypes.ELECTRIC_SPARK, 15);
		play(level, to, SoundEvents.TRIDENT_THUNDER.value(), 0.3F, 1.9F);
	}

	// --- Great words -------------------------------------------------------------------------------------------------------

	private static void great(ServerLevel level, LivingEntity bearer, LivingEntity other, Great word, double force) {
		play(level, bearer, SoundEvents.BEACON_POWER_SELECT, 0.8F, 0.8F);
		switch (word) {
			case WILDFIRE -> {
				for (int i = 0; i < 40; i++) {
					double angle = Math.PI * 2 * i / 40;
					level.sendParticles(ParticleTypes.FLAME, bearer.getX(), bearer.getY() + 0.4, bearer.getZ(), 0, Math.cos(angle), 0.05, Math.sin(angle), 0.55);
				}
				for (LivingEntity foe : foes(level, bearer, bearer.position(), WIDE)) {
					hurt(level, bearer, foe, 3 * force);
					foe.igniteForSeconds((float) (4 + 2 * force));
				}
			}
			case BLIZZARD, TEMPEST, SANCTUARY -> FIELDS.add(new Field(level, bearer, word, force, word == Great.TEMPEST ? 3 + force : 6 + 2 * force));
			case THUNDERSTEP -> {
				Vec3 from = bearer.position();
				step(level, bearer, bearer.getLookAngle(), 6 + 3 * force);
				Vec3 way = bearer.position().subtract(from);
				for (LivingEntity foe : foes(level, bearer, from.add(way.scale(0.5)), way.length() / 2 + 3)) {
					double along = Math.clamp(foe.position().subtract(from).dot(way) / Math.max(0.01, way.lengthSqr()), 0, 1);
					if (!foe.position().closerThan(from.add(way.scale(along)), 2.5)) continue;
					spark(level, bearer, foe);
					hurt(level, bearer, foe, 5 * force);
				}
			}
			case NIGHTGATE -> {
				LivingEntity foe = other != null ? other : foes(level, bearer, bearer.position(), 2 * WIDE).stream().findFirst().orElse(null);
				if (foe != null) {
					Vec3 look = flat(Vec3.directionFromRotation(0, foe.getYHeadRot())), behind = foe.position().subtract(look.scale(1.2 + foe.getBbWidth() / 2));
					if (isFree(level, bearer, behind)) {
						put(level, bearer, behind);
						bearer.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, foe.getEyePosition());
					}
				}
				vanish(level, bearer, 2 + force);
				give(bearer, MobEffects.STRENGTH, 2 + force, 1, bearer);
			}
			case WINTER_SLEEP -> {
				double seconds = 2.5 + force;
				ASLEEP.put(bearer, level.getGameTime() + (long) (seconds * SECOND));
				give(bearer, MobEffects.SLOWNESS, seconds, 9, bearer);
				give(bearer, MobEffects.WEAKNESS, seconds, 9, bearer);
				bearer.clearFire();
				play(level, bearer, SoundEvents.BRITTLE_ICE_CRACK, 1, 0.6F);
				FIELDS.add(new Field(level, bearer, word, force, seconds));
			}
			case GRAVE -> {
				for (LivingEntity foe : foes(level, bearer, bearer.position(), WIDE)) {
					burst(level, foe, ParticleTypes.SQUID_INK, 10);
					give(foe, MobEffects.SLOWNESS, 2.5 + 1.5 * force, 9, bearer);
					give(foe, MobEffects.BLINDNESS, 2.5 + 1.5 * force, 0, bearer);
				}
				play(level, bearer, SoundEvents.WARDEN_DIG, 1, 0.5F);
			}
			case EMBERHEART -> {
				int burning = 0;
				for (LivingEntity foe : foes(level, bearer, bearer.position(), 1.5 * WIDE)) {
					if (!foe.isOnFire()) continue;
					hurt(level, bearer, foe, 2 * force);
					burst(level, foe, ParticleTypes.SOUL_FIRE_FLAME, 12);
					burning++;
				}
				burst(level, bearer, ParticleTypes.HEART, 2 + burning);
				bearer.heal((float) (force * (1 + 2.5 * Math.min(4, burning))));
			}
		}
	}

	/** Called every tick for each dimension. */
	static void tick(ServerLevel level) {
		long now = level.getGameTime();
		for (Iterator<Field> all = FIELDS.iterator(); all.hasNext(); ) {
			Field field = all.next();
			if (field.level != level) continue;
			if (now >= field.until || !field.owner.isAlive() || field.owner.level() != level) {
				all.remove();
				continue;
			}
			long left = field.until - now;
			switch (field.word) {
				case BLIZZARD -> blizzard(field, left);
				case TEMPEST -> {
					if (left % HALF != 0) continue;
					List<LivingEntity> foes = foes(level, field.owner, field.owner.position(), WIDE + 2);
					if (foes.isEmpty()) continue;
					LivingEntity foe = foes.get((int) (left / HALF % foes.size()));
					spark(level, field.owner, foe);
					hurt(level, field.owner, foe, 2.5 * field.force);
				}
				case SANCTUARY -> {
					ring(level, field.middle, NEAR, ParticleTypes.HAPPY_VILLAGER, left);
					if (left % SECOND != 0) continue;
					for (LivingEntity friend : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(field.middle, 2 * NEAR, 2 * NEAR, 2 * NEAR), e -> e.isAlive() && isFriend(field.owner, e) && e.position().closerThan(field.middle, NEAR))) {
						give(friend, MobEffects.RESISTANCE, 1.5, field.force >= 1.4 ? 1 : 0, field.owner);
						friend.heal((float) (0.8 * field.force));
					}
				}
				default -> {
					burst(level, field.owner, ParticleTypes.SNOWFLAKE, 3);
					if (left % HALF == 0) field.owner.heal((float) field.force);
				}
			}
		}
	}

	private static void blizzard(Field field, long left) {
		Vec3 middle = field.owner.position();
		field.level.sendParticles(ParticleTypes.SNOWFLAKE, middle.x, middle.y + 1.5, middle.z, 14, WIDE / 2.2, 1.2, WIDE / 2.2, 0.12);
		for (Projectile shot : field.level.getEntitiesOfClass(Projectile.class, field.owner.getBoundingBox().inflate(WIDE), p -> p.getOwner() instanceof LivingEntity shooter && isFoe(field.owner, shooter))) {
			shot.setDeltaMovement(shot.getDeltaMovement().multiply(0.2, 0.5, 0.2));
			shot.needsSync = true;
		}
		if (left % SECOND != 0) return;
		for (LivingEntity foe : foes(field.level, field.owner, middle, WIDE)) {
			hurt(field.level, field.owner, foe, field.force);
			give(foe, MobEffects.SLOWNESS, 2, 2, field.owner);
		}
	}

	private static void ring(ServerLevel level, Vec3 middle, double reach, ParticleOptions kind, long time) {
		for (int i = 0; i < 4; i++) {
			double angle = time * 0.15 + i * Math.PI / 2;
			level.sendParticles(kind, middle.x + Math.cos(angle) * reach, middle.y + 0.2, middle.z + Math.sin(angle) * reach, 1, 0, 0.1, 0, 0);
		}
	}
}
