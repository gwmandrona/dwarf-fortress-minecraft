package io.github.gwmandrona.dfworlds.kitchen;

import io.github.gwmandrona.dfworlds.civic.Drinking;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.embark.Origins;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;

/** What the {@link Boon}s do. Each is a status effect. What a player ate decides which they have, so that milk washes out none of them. */
public final class Boons {
	private static final int SECOND = 20, DARK = 7;
	private static final long CALM = 200;
	private static final double HARDY = 1.25;

	private static final Map<Boon, Holder<MobEffect>> EFFECTS = new EnumMap<>(Boon.class);
	/** Gone when they die, like any other effect. */
	private static final AttachmentType<Meals> MEALS = AttachmentRegistry.create(Cookery.id("meals"), builder -> builder.persistent(Codecs.MEALS));
	private static final Map<LivingEntity, Long> HURT = new WeakHashMap<>();

	private static final class Power extends MobEffect {
		private final Boon boon;

		private Power(Boon boon, int color) {
			super(MobEffectCategory.BENEFICIAL, color);
			this.boon = boon;
		}

		private Power with(Holder<Attribute> attribute, double amount, Operation how) {
			addAttributeModifier(attribute, Cookery.id("boon_" + boon.id()), amount, how);
			return this;
		}

		@Override
		public boolean shouldApplyEffectTickThisTick(int left, int amplifier) { return boon == Boon.HEARTH && left % (Boon.pause(amplifier + 1) * SECOND) == 0; }

		@Override
		public boolean applyEffectTick(ServerLevel level, LivingEntity who, int amplifier) {
			if (level.getGameTime() - HURT.getOrDefault(who, -CALM) >= CALM && who.getHealth() < who.getMaxHealth()) who.heal(1);
			return true;
		}
	}

	private Boons() {}

	static void init() {
		for (Boon boon : Boon.values()) EFFECTS.put(boon, Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, Cookery.id("boon_" + boon.id()), power(boon)));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (taken > 0 && victim.hasEffect(EFFECTS.get(Boon.HEARTH))) HURT.put(victim, victim.level().getGameTime());
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if ((server.getTickCount() + player.getId()) % SECOND == 0 && player.isAlive()) digest(player, SECOND);
			}
		});
	}

	private static Power power(Boon boon) {
		return switch (boon) {
			case ROAD -> new Power(boon, 0xD8B46A).with(Attributes.MOVEMENT_SPEED, boon.step(), Operation.ADD_MULTIPLIED_TOTAL);
			case DELVE -> new Power(boon, 0xB07A4A).with(Attributes.BLOCK_BREAK_SPEED, boon.step(), Operation.ADD_MULTIPLIED_TOTAL);
			case CHASE -> new Power(boon, 0x6A9A4A);
			case WALL -> new Power(boon, 0xC84A3A).with(Attributes.MAX_HEALTH, boon.step(), Operation.ADD_VALUE);
			case WAVES -> new Power(boon, 0x4A8AC8).with(Attributes.WATER_MOVEMENT_EFFICIENCY, boon.step(), Operation.ADD_VALUE).with(Attributes.OXYGEN_BONUS, 1, Operation.ADD_VALUE).with(Attributes.LUCK, 0.5, Operation.ADD_VALUE);
			case WATCH -> new Power(boon, 0x5A5A9A);
			case CRAFT -> new Power(boon, 0xE8D88A);
			case HEARTH -> new Power(boon, 0xE88A3A);
		};
	}

	public static Holder<MobEffect> effect(Boon boon) { return EFFECTS.get(boon); }

	/** From 1, or 0 if they do not have it. */
	public static int level(LivingEntity who, Boon boon) {
		MobEffectInstance now = who.getEffect(EFFECTS.get(boon));
		return now == null ? 0 : now.getAmplifier() + 1;
	}

	/** How much of a blow is left for whoever ate well before a night out. */
	public static double shelter(LivingEntity who) {
		int level = level(who, Boon.WATCH);
		return level == 0 || who.level().getMaxLocalRawBrightness(who.blockPosition()) > DARK ? 1 : 1 - Boon.WATCH.step() * level;
	}

	/** How much more a hunter does to this one. */
	public static double edge(LivingEntity who, LivingEntity victim) {
		int level = level(who, Boon.CHASE);
		return level > 0 && (victim instanceof Animal || victim instanceof Mob mob && MobRoles.of(mob) == Role.BEAST) ? 1 + Boon.CHASE.step() * level : 1;
	}

	/** Practice with a clear head. */
	public static int practice(ServerPlayer player, int amount) {
		int level = level(player, Boon.CRAFT);
		if (level == 0 || amount <= 0) return amount;
		double more = amount * Boon.CRAFT.step() * level;
		return amount + (int) more + (player.getRandom().nextDouble() < more - (int) more ? 1 : 0);
	}

	static Meals of(ServerPlayer player) { return player.getAttachedOrElse(MEALS, Meals.NONE); }

	private static void digest(ServerPlayer player, int ticks) {
		Meals before = of(player);
		if (before.isEmpty()) return;
		set(player, before.after(ticks), before);
	}

	private static void set(ServerPlayer player, Meals now, Meals before) {
		if (now.isEmpty()) player.removeAttached(MEALS);
		else player.setAttached(MEALS, now);
		Map<Boon, Meals.Now> boons = now.boons();
		for (Boon boon : Boon.values()) {
			Meals.Now wanted = boons.get(boon);
			MobEffectInstance has = player.getEffect(EFFECTS.get(boon));
			if (wanted == null) {
				if (has != null && before.boons().containsKey(boon)) player.removeEffect(EFFECTS.get(boon));
			} else if (has == null || has.getAmplifier() != wanted.level() - 1 || Math.abs(has.getDuration() - wanted.ticks()) > 2 * SECOND) {
				give(player, boon, wanted.level(), wanted.ticks());
			}
		}
	}

	private static void give(LivingEntity who, Boon boon, int level, int ticks) {
		int before = level(who, boon);
		float health = who.getHealth();
		who.removeEffect(EFFECTS.get(boon));
		who.addEffect(new MobEffectInstance(EFFECTS.get(boon), ticks, level - 1, false, false, true));
		// The new hearts are full ones, and changing nothing costs nothing.
		if (boon == Boon.WALL) who.setHealth((float) Math.min(who.getMaxHealth(), health + Math.max(0, level - before) * boon.step()));
	}

	/** Somebody ate this, alone. */
	public static void eat(ServerLevel level, LivingEntity who, Serving serving) {
		eat(who, serving.course(Cookery.clock(level)));
		if (who instanceof ServerPlayer player) Cookbook.taste(player, serving);
	}

	/** Also for what a whole table did. */
	static void eat(LivingEntity who, Meals.Course course) {
		if (Affliction.isVampire(who)) return;
		if (who instanceof ServerPlayer player) {
			Meals before = of(player), now = before.eat(course);
			if (now == before) player.sendOverlayMessage(Component.literal("That was good, but " + before.meal().title() + " still does you more good."));
			set(player, now, before);
		} else {
			course.boons().forEach((boon, strength) -> {
				if (level(who, boon) <= strength) give(who, boon, strength, course.ticks());
			});
		}
	}

	static void drink(ServerLevel level, LivingEntity who, Pour pour) {
		if (Affliction.isVampire(who)) return;
		boolean dwarf = isDwarf(who);
		// Dwarves were made for this.
		Meals.Course course = new Meals.Course(pour.title(), pour.boons(), (int) (pour.seconds() * SECOND * (dwarf ? HARDY : 1)));
		if (who instanceof ServerPlayer player) {
			Meals before = of(player);
			set(player, before.drink(course), before);
			Drinking.goesToTheHead(player, dwarf ? (pour.liquor().strength() + 1) / 2 : pour.liquor().strength());
		} else {
			course.boons().forEach((boon, strength) -> {
				if (level(who, boon) <= strength) give(who, boon, strength, course.ticks());
			});
		}
	}

	private static boolean isDwarf(LivingEntity who) { return who instanceof ServerPlayer player && Origins.of(player).filter(o -> o.race().equals("DWARF")).isPresent(); }

	static void forget(ServerPlayer player) {
		player.removeAttached(MEALS);
		for (Holder<MobEffect> effect : List.copyOf(EFFECTS.values())) player.removeEffect(effect);
	}
}
