package io.github.gwmandrona.dfworlds.rune;

import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** What the rune carver of a town can teach. Prices are in silver. */
public final class RuneLessons {
	public static final int RUNE = 5, RULE = 8, RUBBING = 6;
	/** For each rune on a thing that the player cannot read. */
	private static final int READ = 4;

	private RuneLessons() {}

	private static List<Sense> open(ServerPlayer player) {
		Cipher cipher = Runebook.of(player);
		return Stream.of(Sense.values()).filter(sense -> !cipher.knows(sense)).toList();
	}

	public static boolean knowsAll(ServerPlayer player) { return open(player).isEmpty(); }

	public static boolean knowsRule(ServerPlayer player) { return Runebook.of(player).knowsDirection(); }

	public static String greeting(ServerPlayer player) {
		return knowsAll(player) ? "You read them better than I do. What brings you here?" : "The old runes still work, if one knows how to put them together. Look for the stones beside old places. I can help you with the rest.";
	}

	/** One they have seen somewhere, if there is any. */
	public static String teach(ServerPlayer player, Random random) {
		Script script = Runes.script(player.level());
		Cipher cipher = Runebook.of(player);
		List<Sense> open = open(player), met = open.stream().filter(sense -> cipher.seen().contains(script.sign(sense))).toList(), from = met.isEmpty() ? open : met;
		Sense sense = from.get(random.nextInt(from.size()));
		Runebook.change(player, book -> book.teach(sense));
		return "Watch my hand. This is " + script.name(script.sign(sense)) + ", and it means " + sense.word() + ". " + sense.about();
	}

	public static String teachRule(ServerPlayer player) {
		Runebook.change(player, Cipher::teachDirection);
		return Runebook.direction(Runes.script(player.level())) + " And a power must stand right beside its moment.";
	}

	/** Whether there are runes on it that the player cannot read. */
	public static boolean isRiddle(ServerPlayer player, ItemStack stack) { return Carving.of(stack) != null && priceOf(player, stack) > 0; }

	public static int priceOf(ServerPlayer player, ItemStack stack) {
		Cipher cipher = Runebook.of(player);
		return READ * (int) Carving.of(stack).signs().stream().distinct().filter(sign -> cipher.known(sign) == null).count();
	}

	public static String explain(ServerPlayer player, ItemStack stack) {
		Script script = Runes.script(player.level());
		List<Integer> signs = Carving.of(stack).signs();
		Runebook.change(player, book -> {
			signs.stream().map(script::sense).filter(java.util.Objects::nonNull).forEach(book::teach);
			return null;
		});
		return String.join(" ", Reading.of(script, signs).describe());
	}

	public static ItemStack rubbing(ServerPlayer player) { return RubbingItem.create(player.level(), new Random(player.getRandom().nextLong())); }
}
