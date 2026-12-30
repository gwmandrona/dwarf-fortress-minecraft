package io.github.gwmandrona.dfworlds.blight;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.Turned;
import io.github.gwmandrona.dfworlds.ui.HudView;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import io.github.gwmandrona.dfworlds.wilds.Landscape;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** What cursed rain and clouds do to players and creatures who are out in them. */
final class Exposed {
	static final ResourceKey<DamageType> HUSKED = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "husked"));
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	/** Blisters never take more than leaves this. */
	private static final float SORE = 6;
	/** The chance that a creature in a cloud is lost, each time it is looked at. */
	private static final float LOST = 0.2F;
	private static final int HOME = 16;

	/** What someone has on them, and how much of it. */
	private record Film(Fall fall, double amount) {}

	/** A player who respawns is a new object, and clean. */
	private static final Map<ServerPlayer, Film> FILMS = new WeakHashMap<>();

	private Exposed() {
	}

	/** Once a second for each player. @param rain what falls on their land, or null */
	static void tick(ServerPlayer player, Blight blight, Fall rain) {
		ServerLevel level = player.level();
		Film film = FILMS.get(player);
		if (player.isCreative() || !player.isAlive()) {
			FILMS.remove(player);
			return;
		}
		boolean inCloud = blight != null && blight.cloud() != null && CursedLands.murkOn(level, player).isPresent();
		Fall fall = inCloud ? blight.cloud() : rain != null && CursedLands.isOpen(level, player.blockPosition().above()) ? rain : null;
		if (fall == null || player.isUnderWater()) {
			if (film == null) return;
			double left = Exposure.less(film.amount, player.isInWaterOrRain() || level.getFluidState(player.blockPosition()).is(FluidTags.WATER));
			if (left <= 0) FILMS.remove(player);
			else FILMS.put(player, film = new Film(film.fall, left));
			if (left > 0) suffer(player, film);
			return;
		}
		ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
		boolean hood = head.is(Growths.HOOD);
		int pieces = 0;
		for (EquipmentSlot slot : ARMOR) if (!player.getItemBySlot(slot).isEmpty() && !(hood && slot == EquipmentSlot.HEAD)) pieces++;
		if (hood) head.hurtAndBreak(1, player, EquipmentSlot.HEAD);
		// The worse of two things is the one that is felt.
		Fall worse = film == null || fall.harm() == Harm.HUSKS || film.fall.harm() != Harm.HUSKS ? fall : film.fall;
		double before = film == null ? 0 : film.amount;
		film = new Film(worse, Exposure.more(before, fall.harm(), Exposure.cover(pieces, hood)));
		FILMS.put(player, film);
		if (before < Exposure.FELT && film.amount >= Exposure.FELT && fall.harm() == Harm.HUSKS) {
			CursedLands.say(player, "Your skin tightens and goes gray. Get out of the " + fall.name() + ", and wash it off!", ChatFormatting.RED);
		}
		suffer(player, film);
	}

	private static void suffer(ServerPlayer player, Film film) {
		if (film.amount < Exposure.FELT) return;
		boolean worst = film.amount >= Exposure.WORST;
		long second = player.level().getGameTime() / 20;
		switch (film.fall.harm()) {
			case NONE -> { }
			case SICKENS -> give(player, MobEffects.HUNGER, worst ? 1 : 0);
			case NUMBS -> {
				give(player, MobEffects.SLOWNESS, worst ? 1 : 0);
				give(player, MobEffects.MINING_FATIGUE, 0);
			}
			case WEAKENS -> give(player, MobEffects.WEAKNESS, worst ? 1 : 0);
			case BLINDS -> give(player, worst ? MobEffects.BLINDNESS : MobEffects.DARKNESS, 0);
			case BLISTERS -> {
				if (second % (worst ? 2 : 4) == 0 && player.getHealth() > SORE) hurt(player, 1);
			}
			case HUSKS -> {
				give(player, MobEffects.WEAKNESS, 0);
				give(player, MobEffects.SLOWNESS, 0);
				if (worst && second % 2 == 0) hurt(player, 2);
			}
		}
	}

	private static void give(ServerPlayer player, Holder<MobEffect> effect, int strength) { player.addEffect(new MobEffectInstance(effect, 70, strength, true, false, true)); }

	private static void hurt(ServerPlayer player, float damage) {
		if (player.level().getDifficulty() == Difficulty.PEACEFUL) return;
		player.hurtServer(player.level(), player.level().damageSources().source(HUSKED), damage);
	}

	static void clean(ServerPlayer player) { FILMS.remove(player); }

	/** From 0 to 1. */
	static double amountOn(ServerPlayer player) { return Optional.ofNullable(FILMS.get(player)).map(Film::amount).orElse(0.0); }

	/** True for a player whom a cloud has all but turned. */
	static boolean isTurning(ServerPlayer player) {
		Film film = FILMS.get(player);
		return film != null && film.fall.harm() == Harm.HUSKS && film.amount >= Exposure.FELT;
	}

	static Optional<HudView.Condition> condition(ServerPlayer player) {
		Film film = FILMS.get(player);
		if (film == null) return Optional.empty();
		// In steps, or the line would flicker.
		int percent = (int) Math.ceil(film.amount * 10) * 10;
		return Optional.of(new HudView.Condition(film.fall.title() + " " + percent + "%", film.fall.harm() == Harm.NONE ? "Disgusting, but harmless" : "Get out of it, and wash it off", film.fall.harm() == Harm.NONE ? HudView.Mood.NOTABLE : HudView.Mood.BAD));
	}

	/** True for an animal by a house. It may be somebody's, even if nobody tamed it. */
	static boolean isAtHome(ServerLevel level, LivingEntity creature) { return creature instanceof Animal && Landscape.isSettled(level, creature.blockPosition(), HOME); }

	/** What a cloud does to the creatures in it. Those with a name in history or a master are spared, because nobody should lose them unseen. */
	static void creatures(ServerLevel level, Murk murk, Blight blight) {
		if (blight == null || blight.cloud() == null || blight.cloud().harm() != Harm.HUSKS || level.getDifficulty() == Difficulty.PEACEFUL) return;
		long now = level.getGameTime();
		double x = murk.x(now), z = murk.z(now);
		int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) x, (int) z);
		AABB area = new AABB(x - murk.radius(), ground - 16, z - murk.radius(), x + murk.radius(), ground + 16, z + murk.radius());
		for (Mob mob : level.getEntitiesOfClass(Mob.class, area, Turned::canTurn)) {
			if (level.getRandom().nextFloat() >= LOST || isAtHome(level, mob) || CursedLands.murkOn(level, mob).isEmpty()) continue;
			BlockPos at = mob.blockPosition();
			if (Turned.turn(level, mob, blight.word()) != null) level.sendParticles(ParticleTypes.LARGE_SMOKE, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 12, 0.4, 0.6, 0.4, 0.01);
		}
	}
}
