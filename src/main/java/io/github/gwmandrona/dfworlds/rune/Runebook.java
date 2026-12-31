package io.github.gwmandrona.dfworlds.rune;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.guide.Milestone;
import io.github.gwmandrona.dfworlds.guide.Progress;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Keeps what each player knows about runes. It survives death, but another character has to begin anew. */
public final class Runebook {
	private static final AttachmentType<List<String>> BOOK = AttachmentRegistry.create(Runes.id("runebook"), builder -> builder.persistent(Codec.STRING.listOf()).copyOnDeath());
	private static final int DISCOVERY = 80;
	/** What a wrong word costs, and how long the runes do not listen after it. */
	private static final float STING = 3;
	static final int DEAF = 400;
	private static final Map<UUID, Long> STUNG = new HashMap<>();

	private Runebook() {}

	static void init() { ServerLifecycleEvents.SERVER_STOPPED.register(server -> STUNG.clear()); }

	/** A copy. Changes count only if they are made through {@link #change}. */
	public static Cipher of(ServerPlayer player) { return Cipher.read(Runes.script(player.level()), player.getAttachedOrElse(BOOK, List.of())); }

	/** Changes what a player knows, and tells them which runes that made clear. */
	static <T> T change(ServerPlayer player, Function<Cipher, T> what) {
		Cipher before = of(player), now = of(player);
		T answer = what.apply(now);
		List<String> lines = now.write();
		if (lines.equals(before.write())) return answer;
		player.setAttached(BOOK, lines);
		Script script = Runes.script(player.level());
		boolean learns = EverydaySkills.learns(player);
		for (int sign : now.newSince(before)) {
			player.sendSystemMessage(Component.literal("You know the rune ").append(Carving.letters(List.of(sign)).withStyle(ChatFormatting.AQUA)).append(" " + script.name(sign) + ". It means " + now.known(sign).word() + ".").withStyle(ChatFormatting.GOLD));
			if (learns) PlayerSkills.practice(player, Skill.ENGRAVER, DISCOVERY);
			Progress.did(player, Milestone.READ_RUNES);
		}
		if (!before.knowsDirection() && now.knowsDirection()) {
			player.sendSystemMessage(Component.literal(direction(script)).withStyle(ChatFormatting.GOLD));
		}
		RunePayloads.send(player);
		return answer;
	}

	static String direction(Script script) {
		return script.outwardFirst() ? "In this world, a power before the moment goes out to others, and one after it comes to you." : "In this world, a power before the moment comes to you, and one after it goes out to others.";
	}

	public static void forget(ServerPlayer player) {
		player.removeAttached(BOOK);
		RunePayloads.send(player);
	}

	/** For tests: the tongue is no longer numb. */
	static void forgetSting(ServerPlayer player) { STUNG.remove(player.getUUID()); }

	/** A player reads something of old times that has runes and plain words. */
	static void find(ServerPlayer player, Clue clue, boolean opens) {
		boolean isNew = change(player, cipher -> cipher.add(clue));
		player.level().playSound(null, player.blockPosition(), isNew ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.BOOK_PAGE_TURN.value(), SoundSource.PLAYERS, 0.8F, 0.8F);
		if (!RunePayloads.canShow(player)) {
			player.sendSystemMessage(Component.literal(clue.title() + ": ").append(Carving.letters(clue.signs())).append(" " + clue.plain()));
		} else if (opens) {
			RunePayloads.show(player, RunePayloads.Page.STONES);
		}
	}

	/** A player looks at runes with no plain words beside them. */
	static void look(ServerPlayer player, List<Integer> signs) {
		change(player, cipher -> cipher.see(signs));
		Cipher cipher = of(player);
		player.sendSystemMessage(Component.empty().append(Carving.letters(signs).withStyle(ChatFormatting.AQUA)).append(" " + (cipher.knowsAll(signs) ? String.join(" ", Reading.of(Runes.script(player.level()), signs).describe()) : "You cannot read all of this yet.")));
	}

	/** What stands on an altar. Shown once somebody has prayed there. */
	public static void altar(ServerPlayer player, HistoricalFigure god) {
		Clue clue = Inscriptions.altar(Runes.script(player.level()), god, new Random(god.id() * 7919L));
		if (of(player).clues().stream().anyMatch(old -> old.signs().equals(clue.signs()))) return;
		player.sendSystemMessage(Component.literal("As you look up, you see runes in the altar: ").append(Carving.letters(clue.signs()).withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.GRAY));
		find(player, clue, false);
	}

	/**
	 * The runes on a gate, which opens for whoever reads them aloud.
	 *
	 * @param place the name of what lies behind it
	 */
	public static Cipher.Answer gate(ServerPlayer player, String place, int site) {
		Clue clue = Inscriptions.gate(Runes.script(player.level()), Names.within(place), new Random(site * 104729L));
		if (of(player).clues().stream().noneMatch(old -> old.signs().equals(clue.signs()))) {
			player.sendSystemMessage(Component.literal("Runes run along the bars: ").append(Carving.letters(clue.signs()).withStyle(ChatFormatting.AQUA)).append(" " + clue.plain()).withStyle(ChatFormatting.GRAY));
			find(player, clue, false);
			return Cipher.Answer.UNFINISHED;
		}
		return aloud(player, clue.signs());
	}

	/** Reads runes aloud. A wrong word stings, but it never kills. */
	static Cipher.Answer aloud(ServerPlayer player, List<Integer> signs) {
		long now = player.level().getGameTime(), until = STUNG.getOrDefault(player.getUUID(), 0L);
		if (now < until && until - now <= DEAF && !of(player).knowsAll(signs)) {
			player.sendOverlayMessage(Component.literal("Your tongue is still numb. Wait a little."));
			return Cipher.Answer.UNFINISHED;
		}
		Cipher.Answer answer = change(player, cipher -> cipher.readAloud(signs));
		switch (answer) {
			case RIGHT -> {
				player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.7F, 1.4F);
				player.sendOverlayMessage(Component.literal("The runes answer you."));
			}
			case WRONG -> {
				STUNG.put(player.getUUID(), now + DEAF);
				player.level().playSound(null, player.blockPosition(), SoundEvents.DECORATED_POT_SHATTER, SoundSource.PLAYERS, 1, 0.5F);
				player.hurtServer(player.level(), player.damageSources().magic(), Math.min(STING, Math.max(0, player.getHealth() - 1)));
				player.sendOverlayMessage(Component.literal("At least one of these words is wrong, and it stings."));
			}
			case UNFINISHED -> player.sendOverlayMessage(Component.literal("You cannot read all of these runes. Pencil in what you think they mean."));
		}
		return answer;
	}
}
