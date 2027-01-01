package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.guild.Secrets;
import io.github.gwmandrona.dfworlds.guild.Secret;
import io.github.gwmandrona.dfworlds.alchemy.Virtue;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.kitchen.Boons;
import io.github.gwmandrona.dfworlds.smithing.Blows;
import io.github.gwmandrona.dfworlds.story.Threat;
import io.github.gwmandrona.dfworlds.smithing.Cast;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** What a player's weapon does to a beast: how it goes through its hide, whether it met a weak moment, and whether the beast can bear its metal. */
public final class Wounds {
	/** A blow at the right moment, and one with the right metal. Both together are nearly as good as two blows. */
	public static final float OPEN = 1.4F, BURNS = 1.4F;
	/** All of it together does no more than this. */
	private static final double MOST = 2.2;
	/** Whoever drops on something already hits hard in Minecraft. */
	public static final float FROM_ABOVE = 1.2F;
	private static final int RECOVERS = 30, REMEMBERS = 200;
	private static final double FAR = 10, HEAD = 0.72;
	private static final int BRIGHT = 12;
	/** How long a beast reels, and how long after that nothing makes it reel again. */
	public static final int REELS = 120, STEADY = 200;
	private static final float REELING = 0.7F;

	/** What is special about a blow, until it is known if it lands. */
	private record Blow(DamageSource source, LivingEntity victim, Species species, boolean open, boolean burns, Set<Metal> metals) {}

	private static final class State {
		private long struckAt = Long.MIN_VALUE / 2, hurtAt = Long.MIN_VALUE / 2, reelsUntil = Long.MIN_VALUE / 2;
		private int blows;
		private boolean open;
	}

	private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();
	private static Blow last;

	private Wounds() {}

	private static State state(LivingEntity beast) { return STATES.computeIfAbsent(beast, b -> new State()); }

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (source.getEntity() instanceof Mob attacker) {
				struck(attacker);
				if (victim instanceof ServerPlayer player && Quarries.of(attacker) instanceof Species species) HuntersBook.study(player, species, 1);
			}
			if (taken > 0) landed(victim, source);
		});
		ServerLivingEntityEvents.AFTER_DEATH.register(Wounds::landed);
		// Whoever shoots has struck, whether it hits or not.
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Projectile shot && shot.tickCount == 0 && shot.getOwner() instanceof Mob shooter) struck(shooter);
		});
	}

	/** This beast has just put its weight into something. */
	public static void struck(LivingEntity beast) {
		if (!beast.level().isClientSide()) state(beast).struckAt = beast.level().getGameTime();
	}

	/** True while a beast is too hurt for its tricks. It also hits more weakly, and nothing heals it. */
	public static boolean isReeling(LivingEntity beast) {
		State state = STATES.get(beast);
		return state != null && beast.level().getGameTime() < state.reelsUntil;
	}

	/** Makes a beast reel, even one that has just recovered. */
	public static void stagger(LivingEntity beast) {
		state(beast).reelsUntil = Long.MIN_VALUE / 2;
		reel(beast);
	}

	private static void reel(LivingEntity beast) {
		State state = state(beast);
		long now = beast.level().getGameTime();
		if (now < state.reelsUntil + STEADY || !(beast.level() instanceof ServerLevel level) || !beast.isAlive()) return;
		state.reelsUntil = now + REELS;
		beast.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, REELS, 0, false, false));
		level.sendParticles(ParticleTypes.CRIT, beast.getX(), beast.getY(0.9), beast.getZ(), 20, beast.getBbWidth() / 2, 0.3, beast.getBbWidth() / 2, 0.2);
		level.playSound(null, beast.blockPosition(), SoundEvents.RAVAGER_STUNNED, SoundSource.HOSTILE, 1, 1);
	}

	/** How many times it was hit so far, and whether the last one met a weak moment. For {@link Carcasses}. */
	static int blows(LivingEntity beast) { return STATES.containsKey(beast) ? STATES.get(beast).blows : 0; }
	static boolean wasOpen(LivingEntity beast) { return STATES.containsKey(beast) && STATES.get(beast).open; }

	/** Called with every blow before it lands. @return how much it really hurts */
	public static float damageTo(LivingEntity victim, ServerLevel level, DamageSource source, float damage) {
		last = null;
		damage = Threat.damageTo(victim, source, damage);
		if (damage <= 0 || !CreatureModule.isDfLevel(level)) return damage;
		if (source.getEntity() instanceof LivingEntity attacker && isReeling(attacker)) damage *= REELING;
		if (victim instanceof ServerPlayer player) return damage * (float) (Fittings.shelter(player, source) * Boons.shelter(player));
		if (!(source.getEntity() instanceof ServerPlayer player) || !(Blows.isBlow(source) || source.getDirectEntity() instanceof AbstractArrow)) return damage;
		boolean arrow = source.getDirectEntity() != player;
		ItemStack weapon = source.getWeaponItem() == null ? ItemStack.EMPTY : source.getWeaponItem();
		Species species = Quarries.of(victim);
		boolean open = false, burns = false;
		if (species != null) {
			Weaknesses world = Quarries.world(level);
			double more = species.hide().against(arrow ? Hide.Blow.PIERCE : kindOf(weapon));
			Opening opening = world.opening(species);
			open = isOpen(level, (Mob) victim, player, source, opening);
			if (open) more *= opening == Opening.ABOVE ? FROM_ABOVE : OPEN;
			// A bow may have metal on it, but its arrows do not.
			Set<Metal> metals = arrow ? Set.of() : metalsOf(weapon);
			burns = metals.contains(world.bane(species));
			// Werebeasts have always had this, see Affliction.
			if (burns && !species.id().startsWith("were:")) more *= BURNS;
			damage *= (float) Math.min(MOST, more);
			last = new Blow(source, victim, species, open, burns, metals);
		}
		if (species != null && victim.getHealth() >= victim.getMaxHealth() && Secrets.has(player, Secret.FIRST_BLOW)) damage *= 1.5F;
		return damage * (float) (Fittings.edge(player, victim, weapon, arrow, open) * Boons.edge(player, victim));
	}

	public static Hide.Blow kindOf(ItemStack weapon) {
		return weapon.is(Blows.CUTTING) ? Hide.Blow.CUT : weapon.is(Blows.PIERCING) || weapon.is(ItemTags.PICKAXES) ? Hide.Blow.PIERCE : weapon.is(Blows.CRUSHING) || weapon.is(ItemTags.SHOVELS) ? Hide.Blow.CRUSH : Hide.Blow.OTHER;
	}

	/** The metals in something, as far as beasts care. An alloy has several. */
	public static Set<Metal> metalsOf(ItemStack stack) {
		Set<Metal> all = EnumSet.noneOf(Metal.class);
		Set<String> names = Cast.metalsOf(stack);
		for (Metal metal : Metal.values()) if (names.contains(metal.word())) all.add(metal);
		return all;
	}

	static boolean isOpen(ServerLevel level, Mob beast, ServerPlayer player, DamageSource source, Opening opening) {
		State state = state(beast);
		long now = level.getGameTime();
		boolean arrow = source.getDirectEntity() != player;
		return switch (opening) {
			case BACK -> {
				Vec3 toPlayer = player.position().subtract(beast.position()).multiply(1, 0, 1).normalize(), ahead = Vec3.directionFromRotation(0, beast.yBodyRot);
				yield toPlayer.dot(ahead) < -0.35;
			}
			case RECOVERING -> now - state.struckAt <= RECOVERS;
			case UNAWARE -> beast.getTarget() == null && now - state.hurtAt > REMEMBERS && (player.isCrouching() || arrow && player.distanceTo(beast) > FAR);
			case EATING -> Baits.isEating(beast);
			case HEAD -> {
				double height = beast.getY() + beast.getBbHeight() * HEAD;
				if (arrow) yield source.getDirectEntity().getBoundingBox().getCenter().y >= height;
				Vec3 eye = player.getEyePosition(), far = eye.add(player.getLookAngle().scale(8));
				yield beast.getBoundingBox().inflate(0.2).clip(eye, far).filter(at -> at.y >= height).isPresent();
			}
			case LIGHT -> level.getMaxLocalRawBrightness(beast.blockPosition()) >= BRIGHT;
			case WET -> beast.isInWaterOrRain();
			case ABOVE -> player.fallDistance > 0 && !player.onGround() && !player.isInWater();
		};
	}

	/** Somebody was hurt or killed by what {@link #damageTo} looked at before. */
	private static void landed(LivingEntity victim, DamageSource source) {
		State state = victim instanceof Mob ? state(victim) : null;
		if (state != null) {
			state.blows++;
			state.hurtAt = victim.level().getGameTime();
			state.open = false;
			Baits.disturb((Mob) victim);
		}
		Blow blow = last;
		last = null;
		if (blow == null || blow.source != source || blow.victim != victim || !(source.getEntity() instanceof ServerPlayer player) || !(victim.level() instanceof ServerLevel level)) return;
		state.open = blow.open;
		Weaknesses world = Quarries.world(level);
		if (blow.open) {
			level.sendParticles(ParticleTypes.ENCHANTED_HIT, victim.getX(), victim.getY(0.6), victim.getZ(), 12, victim.getBbWidth() / 3, victim.getBbHeight() / 4, victim.getBbWidth() / 3, 0.2);
			level.playSound(null, victim.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 0.8F, 0.7F);
		}
		if (blow.burns) {
			level.sendParticles(ParticleTypes.LAVA, victim.getX(), victim.getY(0.5), victim.getZ(), 6, 0.3, 0.3, 0.3, 0);
			reel(victim);
		}
		Fittings.after(player, victim, source);
		HuntersBook.change(player, book -> {
			java.util.List<Fact> learned = new java.util.ArrayList<>(book.study(blow.species, victim.isAlive() ? Bestiary.BLOW : Bestiary.KILL));
			if (!victim.isAlive()) book.killed(blow.species);
			// By chance does not count: one has to see it work.
			if (blow.open && book.learn(blow.species, Fact.OPENING)) learned.add(Fact.OPENING);
			if (book.struck(world, blow.species, blow.metals)) learned.add(Fact.BANE);
			return HuntersBook.news(player, blow.species, learned);
		});
	}

	/** Somebody was harmed by a brew. @return true if it is the one that this beast is weak to */
	public static boolean dosed(LivingEntity victim, LivingEntity culprit, Virtue virtue) {
		if (!(culprit instanceof ServerPlayer player) || !CreatureModule.isDfLevel(player.level()) || !(Quarries.of(victim) instanceof Species species)) return false;
		Weaknesses world = Quarries.world(player.level());
		boolean weak = world.frailty(species) == virtue;
		HuntersBook.change(player, book -> HuntersBook.news(player, species, book.dosed(world, species, virtue) ? java.util.List.of(Fact.FRAILTY) : java.util.List.of()));
		if (weak) reel(victim);
		return weak;
	}
}
