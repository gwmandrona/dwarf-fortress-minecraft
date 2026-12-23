package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.List;
import java.util.Locale;

/** What people like to be given. The export does not say, so it is made up, always the same for the same person. */
public final class Tastes {
	/**
	 * @param item Minecraft item id without its namespace
	 * @param name such as "fresh bread"
	 */
	public record Taste(String item, String name) {}

	/** What a gift is worth. */
	public static final int FAVORITE = 12;
	public static final int PLEASANT = 4;

	/** Things that can be found, grown or made without much trouble. */
	private static final List<Taste> ANYONE = List.of(new Taste("bread", "fresh bread"), new Taste("honey_bottle", "honey"),
		new Taste("cookie", "cookies"), new Taste("pumpkin_pie", "pumpkin pie"), new Taste("book", "books"),
		new Taste("amethyst_shard", "amethyst"), new Taste("cooked_beef", "roast beef"), new Taste("apple", "apples"));
	private static final List<Taste> DWARVES = List.of(new Taste("gold_ingot", "gold"), new Taste("iron_ingot", "good iron"),
		new Taste("lapis_lazuli", "lapis lazuli"), new Taste("mushroom_stew", "mushroom stew"), new Taste("coal", "a good lump of coal"));
	/** Elves are no friends of those who bring them dead wood or meat. */
	private static final List<Taste> ELVES = List.of(new Taste("honey_bottle", "honey"), new Taste("sweet_berries", "sweet berries"),
		new Taste("apple", "apples"), new Taste("feather", "feathers"), new Taste("poppy", "poppies"), new Taste("dandelion", "dandelions"),
		new Taste("amethyst_shard", "amethyst"));

	private Tastes() {}

	public static Taste of(HistoricalFigure person) {
		String race = person.race().toUpperCase(Locale.ROOT);
		int luck = Math.floorMod(person.id() * 0x9E3779B9 >>> 7, 1 << 20);
		if (race.equals("ELF")) return ELVES.get(luck % ELVES.size());
		if (race.equals("DWARF") && luck % 2 == 0) return DWARVES.get(luck / 2 % DWARVES.size());
		return ANYONE.get(luck / 2 % ANYONE.size());
	}

	/** True for something anybody would be glad of, even if it is not what they like most. */
	public static boolean isPleasant(String item) {
		return ANYONE.stream().anyMatch(t -> t.item().equals(item)) || DWARVES.stream().anyMatch(t -> t.item().equals(item))
			|| ELVES.stream().anyMatch(t -> t.item().equals(item)) || item.equals("emerald") || item.equals("diamond") || item.equals("cake");
	}
}
