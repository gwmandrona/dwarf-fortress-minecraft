package io.github.gwmandrona.dfworlds.rune;

import io.github.gwmandrona.dfworlds.coin.Money;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Listens for the moments that runes wait for, takes their price, and lets them work. */
public final class Bearers {
	/** So many inscriptions speak at once: what is in the hand first, and then from head to feet. */
	static final int MOST = 3;
	private static final EquipmentSlot[] SLOTS = {EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	/** How far a runestone reaches, and how much weaker it is than runes that somebody carries. */
	static final double STONE_REACH = 12, STONE_FORCE = 0.75;
	private static final float PERIL = 0.3F;
	private static final int SECOND = 20, STILL = 40, CHECK = 5, ASKS_AGAIN = 60;
	private static final double FALL = 3;
	private static final int LEFT = 1, HEALTH = 3, FOOD = 3, WEAR = 10, EXPERIENCE = 15, COPPER = 5;
	/** What each spell on the same thing adds to the price. */
	private static final double JEALOUS = 0.25;

	/** @param slot null for a runestone */
	private record Source(Carving carving, EquipmentSlot slot, ItemStack stack) {}

	private static final class State {
		private final Map<String, Long> rests = new HashMap<>();
		private Vec3 stood = Vec3.ZERO;
		private int still;
		private double fell;
	}

	private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();
	private static final Map<ServerLevel, Set<BlockPos>> STONES = new WeakHashMap<>();
	/** True while runes work, which must not wake others. */
	private static boolean busy;

	private Bearers() {}

	static void init() {
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((entity, level) -> { if (entity instanceof RunestoneBlockEntity) STONES.computeIfAbsent(level, l -> new HashSet<>()).add(entity.getBlockPos()); });
		ServerBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((entity, level) -> { if (entity instanceof RunestoneBlockEntity && STONES.containsKey(level)) STONES.get(level).remove(entity.getBlockPos()); });
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			STATES.clear();
			STONES.clear();
			Workings.clear();
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> {
			if (Workings.isAsleep(victim) && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
			// Runes that wait for a landing also break the fall.
			return !(source.is(DamageTypeTags.IS_FALL) && victim instanceof ServerPlayer player && hear(player, Sense.LANDING, null));
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (busy || !(victim.level() instanceof ServerLevel)) return;
			LivingEntity attacker = source.getEntity() instanceof LivingEntity one && one != victim ? one : null;
			if (attacker != null && isHit(source) && !blocked && taken > 0) hear(attacker, Sense.STRIKE, victim);
			if (taken > 0 && victim.isAlive()) {
				if (attacker != null) {
					Workings.struck(victim, attacker);
					hear(victim, Sense.WOUND, attacker);
				}
				if (victim.getHealth() <= victim.getMaxHealth() * PERIL) hear(victim, Sense.PERIL, attacker);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			if (!busy && source.getEntity() instanceof LivingEntity killer && killer != victim && isEnemy(victim, killer)) hear(killer, Sense.SLAYING, victim);
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			working(() -> Workings.tick(level));
			for (ServerPlayer player : level.players()) tick(player);
		});
	}

	/** A blow, or a shot from a bow. */
	private static boolean isHit(DamageSource source) { return source.getWeaponItem() != null && !source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypeTags.IS_EXPLOSION) && !source.is(DamageTypeTags.WITCH_RESISTANT_TO); }

	/** Nobody gets anything out of killing chickens. */
	private static boolean isEnemy(LivingEntity victim, LivingEntity killer) { return victim instanceof Player || victim instanceof Enemy || victim instanceof Mob mob && mob.getTarget() == killer; }

	private static void working(Runnable what) {
		boolean before = busy;
		busy = true;
		try {
			what.run();
		} finally {
			busy = before;
		}
	}

	private static State state(LivingEntity bearer) { return STATES.computeIfAbsent(bearer, b -> new State()); }

	private static void tick(ServerPlayer player) {
		if (!player.isAlive() || player.isSpectator()) return;
		if (player.tickCount % SECOND == 0) Runestones.check(player);
		if (player.tickCount % SECOND == 7 && Carving.of(player.getMainHandItem()) != null && !Runebook.of(player).seen().containsAll(Carving.of(player.getMainHandItem()).signs())) {
			Runebook.change(player, cipher -> cipher.see(Carving.of(player.getMainHandItem()).signs()));
		}
		State state = STATES.get(player);
		if (player.tickCount % CHECK == 0 && player.isCrouching() && player.onGround()) {
			state = state(player);
			state.still = player.position().distanceToSqr(state.stood) < 0.01 ? state.still + CHECK : 0;
			state.stood = player.position();
			// Once, and again only after they have moved.
			if (state.still == STILL) hear(player, Sense.STILLNESS, null);
		} else if (state != null && !player.isCrouching()) {
			state.still = 0;
		}
		// A short fall does no harm, so nothing else tells of it.
		if (player.fallDistance > 0.5) state(player).fell = player.fallDistance;
		else if (state != null && player.onGround()) {
			if (state.fell >= FALL - 0.3 && !player.isFallFlying()) hear(player, Sense.LANDING, null);
			state.fell = 0;
		}
	}

	/** Everything that speaks for somebody. Dark runes have no voice. */
	private static List<Source> sources(ServerLevel level, LivingEntity bearer) {
		List<Source> all = new ArrayList<>();
		for (EquipmentSlot slot : SLOTS) {
			ItemStack stack = bearer.getItemBySlot(slot);
			Carving carving = Carving.of(stack);
			if (carving == null || all.size() == MOST) continue;
			if (slot == EquipmentSlot.OFFHAND ? !stack.has(DataComponents.BLOCKS_ATTACKS) : slot == EquipmentSlot.MAINHAND && isWorn(stack)) continue;
			all.add(new Source(carving, slot, stack));
			// Others only know what is in their hand.
			if (!(bearer instanceof ServerPlayer)) return all;
		}
		if (bearer instanceof ServerPlayer) stoneNear(level, bearer).ifPresent(all::add);
		return all;
	}

	private static boolean isWorn(ItemStack stack) { return stack.has(DataComponents.EQUIPPABLE) && stack.get(DataComponents.EQUIPPABLE).slot().isArmor(); }

	private static java.util.Optional<Source> stoneNear(ServerLevel level, LivingEntity bearer) {
		Carving best = null;
		double nearest = STONE_REACH * STONE_REACH;
		for (BlockPos pos : STONES.getOrDefault(level, Set.of())) {
			double far = pos.distToCenterSqr(bearer.position());
			if (far > nearest || !(level.getBlockEntity(pos) instanceof RunestoneBlockEntity stone) || stone.carving() == null) continue;
			nearest = far;
			best = stone.carving();
		}
		return best == null ? java.util.Optional.empty() : java.util.Optional.of(new Source(new Carving(best.signs(), best.force() * STONE_FORCE, best.cost()), null, ItemStack.EMPTY));
	}

	/**
	 * A moment has come for somebody.
	 *
	 * @param other whom they hit, who hurt them or whom they killed, or null
	 * @return whether any runes answered
	 */
	static boolean hear(LivingEntity bearer, Sense moment, LivingEntity other) {
		if (busy || !(bearer.level() instanceof ServerLevel level) || !bearer.isAlive() || bearer.isSpectator()) return false;
		boolean any = false;
		for (Source source : sources(level, bearer)) {
			Reading reading = Reading.of(Runes.script(level), source.carving.signs());
			for (Reading.Phrase phrase : reading.phrases()) {
				if (phrase.moment() != moment) continue;
				State state = state(bearer);
				String key = source.slot + "/" + moment;
				long now = level.getGameTime(), until = state.rests.getOrDefault(key, Long.MIN_VALUE);
				if (now < until) continue;
				String missing = pay(bearer, source, reading);
				if (missing != null) {
					state.rests.put(key, now + ASKS_AGAIN);
					((ServerPlayer) bearer).sendOverlayMessage(Component.literal(missing));
					continue;
				}
				state.rests.put(key, now + (long) reading.rest(phrase) * SECOND);
				working(() -> Workings.speak(level, bearer, other, phrase, source.carving.force()));
				if (bearer instanceof ServerPlayer player) Runebook.change(player, cipher -> cipher.watch(source.slot == null ? "A runestone at work" : "Runes on " + source.stack.getHoverName().getString(), source.carving.signs()));
				any = true;
			}
		}
		return any;
	}

	/** For tests: nothing rests any more. */
	static void rested(LivingEntity bearer) { STATES.remove(bearer); }

	/** Takes everything at once, or nothing. @return what the bearer is short of, or null once it is paid */
	private static String pay(LivingEntity bearer, Source source, Reading reading) {
		if (!(bearer instanceof ServerPlayer player) || player.isCreative()) return null;
		int spells = source.stack.isEmpty() ? 0 : source.stack.getEnchantments().size();
		double cost = source.carving.cost() * (1 + JEALOUS * spells);
		int health = amount(HEALTH, cost), food = amount(FOOD, cost), wear = amount(WEAR, cost), experience = amount(EXPERIENCE, cost), copper = amount(COPPER, cost);
		// A runestone wears down what is in the hand.
		EquipmentSlot worn = source.slot == null ? EquipmentSlot.MAINHAND : source.slot;
		for (Sense price : reading.prices()) {
			boolean canPay = switch (price) {
				case BLOOD -> player.getHealth() > health + LEFT;
				case HUNGER -> player.getFoodData().getFoodLevel() >= food;
				case RUST -> player.getItemBySlot(worn).isDamageableItem();
				case MEMORY -> player.totalExperience >= experience;
				case TRIBUTE -> Money.has(player, copper);
				default -> true;
			};
			if (!canPay) return "The runes ask for " + price.word() + ", and you have too little.";
		}
		for (Sense price : reading.prices()) {
			switch (price) {
				case BLOOD -> player.setHealth(player.getHealth() - health);
				case HUNGER -> player.getFoodData().setFoodLevel(player.getFoodData().getFoodLevel() - food);
				case RUST -> player.getItemBySlot(worn).hurtAndBreak(wear, player, worn);
				case MEMORY -> player.giveExperiencePoints(-experience);
				case TRIBUTE -> Money.take(player, copper);
				default -> { }
			}
		}
		return null;
	}

	private static int amount(int usual, double cost) { return Math.max(1, (int) Math.round(usual * cost)); }
}
