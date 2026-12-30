package io.github.gwmandrona.dfworlds.alchemy;

import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** What somebody who knows alchemy can tell a player. Prices are in silver. */
public final class Lessons {
	private static final int LEAST = 3, KNOWN_PER_SILVER = 10;
	public static final int LOOK = 5, PAGE = 15;

	private Lessons() {}

	/** The more somebody knows, the more a new thing costs. */
	public static int price(ServerPlayer player) { return LEAST + Notebook.of(player).known().size() / KNOWN_PER_SILVER; }

	public static boolean knowsAll(ServerPlayer player) { return Notebook.of(player).unknown(new Random()) == null; }

	/** Tells something new, chosen by chance. An empty string if there is nothing left. */
	public static String teach(ServerPlayer player, Random random) {
		Notes.Fact fact = Notebook.of(player).unknown(random);
		return fact == null ? "" : words(player, Notebook.teach(player, List.of(fact)), fact);
	}

	/** True if somebody could tell the player what is in this. */
	public static boolean isRiddle(ServerPlayer player, ItemStack stack) {
		Substance substance = Alchemy.substanceOf(stack);
		return substance != null && !Notebook.of(player).knows(Notes.Fact.of(substance));
	}

	public static String explain(ServerPlayer player, ItemStack stack) {
		if (!isRiddle(player, stack)) return "";
		Notes.Fact fact = Notes.Fact.of(Alchemy.substanceOf(stack));
		return words(player, Notebook.teach(player, List.of(fact)), fact);
	}

	/** What was told first, then what follows from it. */
	private static String words(ServerPlayer player, List<Notes.Fact> learned, Notes.Fact first) {
		Rules rules = Alchemy.rules(player.level());
		return Notebook.tell(rules, first) + learned.stream().filter(f -> !f.equals(first) && f.kind() != Notes.Kind.OPPOSITE).limit(2).map(f -> " So: " + Notebook.tell(rules, f)).collect(Collectors.joining());
	}

	public static ItemStack page(ServerLevel level) { return PageItem.create(level, new Random(level.getRandom().nextLong())); }
}
