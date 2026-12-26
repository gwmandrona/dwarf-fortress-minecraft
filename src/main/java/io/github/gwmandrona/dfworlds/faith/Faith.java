package io.github.gwmandrona.dfworlds.faith;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;

/** What each god thinks of a player, and what comes of it. */
public final class Faith {
	private static final int DAY = 24_000;
	/** A curse is put back this often, so milk only helps for a moment. */
	static final int CURSE_INTERVAL = 100;
	private static final int CURSE_TICKS = 260;

	private static final Codec<Devotion> DEVOTION = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.optionalFieldOf("favor", 0).forGetter(Devotion::favor),
		Codec.LONG.optionalFieldOf("prayed", Devotion.NEVER).forGetter(Devotion::prayed),
		Codec.LONG.optionalFieldOf("offered", Devotion.NEVER).forGetter(Devotion::offered),
		Codec.INT.optionalFieldOf("given", 0).forGetter(Devotion::given),
		Codec.LONG.optionalFieldOf("cast", Devotion.NEVER).forGetter(Devotion::cast),
		Codec.BOOL.optionalFieldOf("warned", false).forGetter(Devotion::warned),
		Codec.LONG.optionalFieldOf("cursed_until", Devotion.NEVER).forGetter(Devotion::cursedUntil)
	).apply(i, Devotion::new));

	/** By the id of the god. */
	private static final AttachmentType<Map<Integer, Devotion>> FAITH = AttachmentRegistry.create(
		Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "faith"),
		builder -> builder.persistent(Codec.unboundedMap(Codec.STRING.xmap(Integer::valueOf, String::valueOf), DEVOTION)).copyOnDeath());

	private Faith() {
	}

	/** Loads the class, which registers its data. */
	static void init() {
	}

	/** Mornings since the world began. Nights slept through and long journeys count. */
	public static long day(ServerLevel level) {
		return Math.floorDiv(level.getDefaultClockTime(), (long) DAY);
	}

	public static Devotion of(ServerPlayer player, int god) {
		return player.getAttachedOrElse(FAITH, Map.of()).getOrDefault(god, Devotion.NONE);
	}

	/** A new character of the same player begins without any of this. */
	public static void forget(ServerPlayer player) {
		player.removeAttached(FAITH);
	}

	public static void set(ServerPlayer player, int god, Devotion devotion) {
		Map<Integer, Devotion> all = new HashMap<>(player.getAttachedOrElse(FAITH, Map.of()));
		all.put(god, devotion);
		player.setAttached(FAITH, Map.copyOf(all));
	}

	/** Someone did what a god asks of its people. */
	public static void please(ServerPlayer player, int god, int earned) { set(player, god, of(player, god).please(earned)); }

	/** True if a god thinks so well of a player that they can speak for it. */
	public static boolean isChosen(ServerPlayer player, int god) { return of(player, god).isChosen(day(player.level())); }

	/** The gods that have chosen a player, the kindest first. */
	public static List<HistoricalFigure> choosing(ServerPlayer player, StoryLevel story) {
		return player.getAttachedOrElse(FAITH, Map.of()).entrySet().stream().filter(e -> isChosen(player, e.getKey())).sorted(Comparator.comparingInt(e -> -e.getValue().favor()))
			.map(e -> story.world().figure(e.getKey())).filter(Objects::nonNull).toList();
	}

	static void bless(ServerPlayer player, Domain domain, boolean greatly) {
		player.addEffect(new MobEffectInstance(effect(domain.blessing()), greatly ? 2 * DAY : DAY, greatly ? 1 : 0, false, false, true));
	}

	/** Puts an effect on the player for a while, without the god being angry. */
	static void trouble(ServerPlayer player, Domain domain, int ticks) {
		player.addEffect(new MobEffectInstance(effect(domain.curse()), ticks, 0, false, false, true));
	}

	/** A god is offended. */
	static void offend(ServerPlayer player, HistoricalFigure god, int anger, String why) {
		set(player, god.id(), of(player, god.id()).offend(anger, day(player.level())));
		player.sendSystemMessage(Component.literal(why + " " + curseNews(player, god)).withStyle(ChatFormatting.RED));
	}

	/** Lets the player feel a curse that was just laid on them, and says how to be rid of it. */
	static String curseNews(ServerPlayer player, HistoricalFigure god) {
		player.removeEffect(effect(domainOf(god).blessing()));
		trouble(player, domainOf(god), CURSE_TICKS);
		player.level().playSound(null, player.blockPosition(), SoundEvents.ELDER_GUARDIAN_CURSE, SoundSource.PLAYERS, 0.7F, 1);
		return Names.title(god.name()) + " has cursed you. " + domainOf(god).curseWords() + " An offering at one of its altars may make amends.";
	}

	/** The gods whose curse is on the player, and for how many more days. */
	public static Map<HistoricalFigure, Long> curses(ServerPlayer player, StoryLevel story) {
		long day = day(player.level());
		Map<HistoricalFigure, Long> curses = new LinkedHashMap<>();
		player.getAttachedOrElse(FAITH, Map.of()).forEach((id, devotion) -> {
			HistoricalFigure god = story.world().figure(id);
			if (god != null && devotion.isCursed(day)) {
				curses.put(god, devotion.cursedUntil() - day);
			}
		});
		return curses;
	}

	static void lift(ServerPlayer player, Domain domain) {
		player.removeEffect(effect(domain.curse()));
	}

	/** Keeps every curse going until its last day. */
	static void suffer(ServerPlayer player, StoryLevel story) {
		long day = day(player.level());
		player.getAttachedOrElse(FAITH, Map.of()).forEach((id, devotion) -> {
			if (devotion.cursedUntil() == Devotion.NEVER) {
				return;
			}
			HistoricalFigure god = story.world().figure(id);
			if (god == null) {
				return;
			}
			if (devotion.isCursed(day)) {
				trouble(player, domainOf(god), CURSE_TICKS);
			} else {
				set(player, id, devotion.released());
				player.sendSystemMessage(Component.literal("The curse of " + Names.title(god.name()) + " is over.").withStyle(ChatFormatting.GRAY));
			}
		});
	}

	static Domain domainOf(HistoricalFigure god) {
		return Domain.of(god);
	}

	private static Holder<MobEffect> effect(String id) {
		return BuiltInRegistries.MOB_EFFECT.get(Identifier.withDefaultNamespace(id)).orElseThrow();
	}
}
