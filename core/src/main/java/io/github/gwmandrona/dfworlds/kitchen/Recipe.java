package io.github.gwmandrona.dfworlds.kitchen;

import io.github.gwmandrona.dfworlds.trade.Worth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * A dish that somebody is proud of. It is better than what comes out of throwing the same things together.
 *
 * @param key    never changes, because players remember it
 * @param people whose dish it is, such as "DWARF"
 * @param site   the town that invented it, or -1 for one that a whole people cooks
 * @param needs  a {@link Fare} in capitals or an item's id for each thing in it
 * @param note   what people say about it
 */
public record Recipe(String key, String people, int site, String title, Style style, Map<Boon, Integer> boons, List<String> needs, String note) {
	private static final int MINUTES = 15, LOCAL_MINUTES = 20, FILLING = 8;

	/** What whole peoples cook. {@code dfworlds/dishes.txt} lists them. */
	public static final List<Recipe> KNOWN = Worth.lines("dishes.txt").stream().map(Recipe::read).toList();

	private static Recipe read(String line) {
		String[] p = Arrays.stream(line.split("\\|")).map(String::strip).toArray(String[]::new);
		return new Recipe(p[0], p[1].toUpperCase(Locale.ROOT), -1, p[2], Style.valueOf(p[3].toUpperCase(Locale.ROOT)),
			boons(Boon.valueOf(p[4].toUpperCase(Locale.ROOT)), 2, Boon.valueOf(p[5].toUpperCase(Locale.ROOT)), 1), Arrays.stream(p[6].split(",")).map(String::strip).toList(), p[7]);
	}

	private static Map<Boon, Integer> boons(Boon first, int level, Boon second, int other) {
		Map<Boon, Integer> boons = new LinkedHashMap<>();
		boons.put(first, level);
		boons.putIfAbsent(second, other);
		return Collections.unmodifiableMap(boons);
	}

	/** The peoples whose dishes are listed. */
	public static List<Recipe> of(String people) {
		List<Recipe> own = KNOWN.stream().filter(r -> r.people.equals(people)).toList();
		return own.isEmpty() ? KNOWN.stream().filter(r -> r.people.equals("HUMAN")).toList() : own;
	}

	/** Null if there is none. Those of towns come from {@link #local}. */
	public static Recipe of(String key, List<Recipe> all) { return all.stream().filter(r -> r.key.equals(key)).findFirst().orElse(null); }

	/** What grows, swims or grazes near those who cook there. */
	private static final Map<String, List<String>> LARDERS = Map.of(
		"DWARF", List.of("dfworlds:plump_helmet", "dfworlds:cave_wheat", "dfworlds:sweet_pod", "dfworlds:quarry_bush", "brown_mushroom", "porkchop", "mutton", "potato"),
		"ELF", List.of("sweet_berries", "glow_berries", "apple", "honey_bottle", "brown_mushroom", "red_mushroom", "beetroot", "melon_slice"),
		"HUMAN", List.of("wheat", "beef", "chicken", "rabbit", "cod", "salmon", "carrot", "pumpkin", "apple", "egg"),
		"GOBLIN", List.of("rabbit", "mutton", "porkchop", "red_mushroom", "spider_eye", "nether_wart"));

	/** What a town is known for. Follows from the world, the town and its people, so nothing about it is saved. Whoever conquers it brings a dish of their own. */
	public static Recipe local(String world, int site, String town, String people) {
		String kin = LARDERS.containsKey(people) ? people : "HUMAN";
		Random dice = new Random(world.hashCode() * 31L + site * 7_919L);
		dice.nextInt();
		List<Ingredient> larder = new ArrayList<>(LARDERS.get(kin).stream().map(Ingredient::of).toList());
		Ingredient main = larder.remove(dice.nextInt(larder.size()));
		Ingredient other = larder.remove(dice.nextInt(larder.size()));
		// The last thing is up to the cook, as long as it is not what the dish has already.
		List<Fare> open = new ArrayList<>(List.of(Fare.ROOT, Fare.MUSHROOM, Fare.SWEET, Fare.SPICE, Fare.DAIRY, Fare.GRAIN));
		if (kin.equals("DWARF")) open.addAll(List.of(Fare.DRINK, Fare.DRINK));
		open.removeIf(f -> f == main.fare() || f == other.fare());
		Fare third = open.get(dice.nextInt(open.size()));
		List<Ingredient> sample = List.of(main, other, Ingredient.ALL.stream().filter(i -> i.fare() == third).findFirst().orElseThrow());
		Style style = Style.of(sample);
		if (style == Style.STEW && dice.nextInt(3) == 0) style = Style.DUMPLINGS;
		Boon second = other.boon() != main.boon() ? other.boon() : Boon.values()[(main.boon().ordinal() + 1 + dice.nextInt(Boon.values().length - 1)) % Boon.values().length];
		String title = main.word() + " " + style.title(), note = switch (dice.nextInt(4)) {
			case 0 -> "Every house in " + town + " makes it a little differently, and only one of them is right.";
			case 1 -> "It was invented in a bad year, and stayed for the good ones.";
			case 2 -> "People who leave " + town + " miss this first.";
			default -> "Nobody in " + town + " agrees who made it first.";
		};
		return new Recipe("site." + site + "." + kin.toLowerCase(Locale.ROOT), kin, site, (dice.nextBoolean() ? title + " of " + town : town + " " + title), style, boons(main.boon(), Boon.MOST, second, 1),
			List.of(main.item(), main.item(), other.item(), third.name()), note);
	}

	/** True if it takes exactly these, in any order. */
	public boolean fits(List<Ingredient> parts) {
		if (parts.size() != needs.size()) return false;
		List<Ingredient> left = new ArrayList<>(parts);
		// Those who want one certain thing choose first.
		for (String need : needs) if (!isOpen(need) && !take(left, need)) return false;
		for (String need : needs) if (isOpen(need) && !take(left, need)) return false;
		return true;
	}

	private static boolean take(List<Ingredient> from, String need) {
		for (int i = 0; i < from.size(); i++) {
			if (takes(need, from.get(i))) {
				from.remove(i);
				return true;
			}
		}
		return false;
	}

	/** True if any of a kind will do. */
	public static boolean isOpen(String need) { return Arrays.stream(Fare.values()).anyMatch(f -> f.name().equals(need)); }

	public static boolean takes(String need, Ingredient part) { return isOpen(need) ? part.fare().name().equals(need) : part.item().equals(need); }

	/** @param parts what went in, or an empty list for a usual one */
	public Dish dish(List<Ingredient> parts) {
		List<Fare> fares = new ArrayList<>(new LinkedHashSet<>(parts.isEmpty() ? needs.stream().map(n -> isOpen(n) ? Fare.valueOf(n) : Ingredient.of(n).fare()).toList() : parts.stream().map(Ingredient::fare).toList()));
		return new Dish(key, title, style, boons, site >= 0 ? LOCAL_MINUTES : MINUTES, FILLING, Kitchen.color(fares), List.copyOf(fares));
	}

	/** For something else to say about who cooks it. */
	public String origin() {
		return switch (people) {
			case "DWARF" -> "dwarven";
			case "ELF" -> "elven";
			case "GOBLIN" -> "goblin";
			default -> "human";
		};
	}

}
