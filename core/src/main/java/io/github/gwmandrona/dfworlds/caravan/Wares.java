package io.github.gwmandrona.dfworlds.caravan;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** What a people sends out into the world, and what it wants in return. The same seed always gives the same goods. */
public final class Wares {
	/** Its name begins with the title of the animal in it. */
	public static final String CAGE = "dfworlds:cage";

	private static final int SOLD = 6;
	private static final int WANTED = 3;

	/**
	 * One thing a caravan deals in.
	 *
	 * @param item     item id, without a namespace for Minecraft's own
	 * @param count    how many change hands at once
	 * @param silver   what they cost in silver. For what the trader wants, how many loads it counts as
	 * @param stock    how often it can be bought or sold
	 * @param name     a name of its own, or an empty string
	 */
	public record Lot(String item, int count, int silver, int stock, String name) {
		static Lot of(String item, int count, int silver, int stock) {
			return new Lot(item, count, silver, stock, "");
		}
	}

	private Wares() {
	}

	/** What a caravan from this people sells. */
	public static List<Lot> sold(String race, long seed) {
		Random random = new Random(seed * 0x9E3779B97F4A7C15L + 1);
		List<Lot> lots = pick(common(race), SOLD, random);
		List<Lot> fine = fine(race);
		lots.add(fine.get(random.nextInt(fine.size())));
		return List.copyOf(lots);
	}

	/** What it buys from anyone it meets. */
	public static List<Lot> wanted(String race, long seed) {
		return List.copyOf(pick(missing(race), WANTED, new Random(seed * 0x9E3779B97F4A7C15L + 2)));
	}

	private static List<Lot> pick(List<Lot> from, int count, Random random) {
		List<Lot> lots = new ArrayList<>(from);
		Collections.shuffle(lots, random);
		return new ArrayList<>(lots.subList(0, Math.min(count, lots.size())));
	}

	private static List<Lot> common(String race) {
		return switch (race) {
			case "DWARF" -> List.of(Lot.of("stone_bricks", 32, 2, 6), Lot.of("polished_andesite", 32, 2, 6), Lot.of("deepslate_bricks", 32, 3, 4),
				Lot.of("lantern", 4, 2, 4), Lot.of("iron_block", 1, 7, 3), Lot.of("gold_ingot", 3, 4, 4), Lot.of("coal", 16, 2, 6),
				Lot.of("redstone", 16, 3, 4), Lot.of("lapis_lazuli", 8, 2, 4), Lot.of("iron_pickaxe", 1, 5, 2), Lot.of("iron_chestplate", 1, 9, 1),
				Lot.of("iron_sword", 1, 5, 2), Lot.of("rail", 16, 5, 3), Lot.of("dfworlds:tin_ingot", 6, 3, 4), Lot.of("dfworlds:steel_ingot", 2, 5, 4), new Lot("honey_bottle", 4, 2, 4, "Dwarven Ale"));
			case "ELF" -> List.of(Lot.of("bow", 1, 4, 2), Lot.of("arrow", 32, 3, 4), Lot.of("oak_sapling", 8, 2, 4), Lot.of("cherry_sapling", 4, 4, 3),
				Lot.of("dark_oak_log", 32, 3, 5), Lot.of("cherry_log", 16, 3, 5), Lot.of("moss_block", 16, 2, 4), Lot.of("glow_berries", 12, 2, 4),
				Lot.of("honeycomb", 8, 3, 3), Lot.of("string", 12, 2, 4), Lot.of("flowering_azalea", 3, 3, 3), Lot.of("vine", 16, 2, 3),
				new Lot("honey_bottle", 4, 2, 4, "Sunshine"));
			default -> List.of(Lot.of("white_wool", 16, 3, 5), Lot.of("glass", 32, 3, 5), Lot.of("bricks", 32, 3, 5), Lot.of("terracotta", 32, 3, 4),
				Lot.of("leather", 8, 3, 4), Lot.of("paper", 24, 2, 4), Lot.of("bread", 8, 2, 6), Lot.of("saddle", 1, 8, 1), Lot.of("lead", 2, 3, 3),
				Lot.of("book", 3, 3, 4), Lot.of("dfworlds:tin_ingot", 6, 3, 4), Lot.of("dfworlds:bronze_ingot", 4, 4, 4), Lot.of("candle", 8, 2, 4), Lot.of("cooked_porkchop", 8, 3, 4), Lot.of("hay_block", 8, 4, 3),
				new Lot("honey_bottle", 4, 2, 4, "Longland Beer"));
		};
	}

	/** One of these, that a town's own shops do not have. */
	private static List<Lot> fine(String race) {
		return switch (race) {
			case "DWARF" -> List.of(Lot.of("diamond", 1, 9, 2), Lot.of("diamond_pickaxe", 1, 24, 1), Lot.of("anvil", 1, 14, 1));
			case "ELF" -> List.of(Lot.of("experience_bottle", 4, 7, 3), Lot.of("spectral_arrow", 16, 6, 2), Lot.of("bee_nest", 1, 12, 1),
				new Lot(CAGE, 1, 24, 1, "Elk Bird in a Cage"), new Lot(CAGE, 1, 30, 1, "Bear in a Cage"), new Lot(CAGE, 1, 20, 1, "Panda in a Cage"));
			default -> List.of(Lot.of("name_tag", 1, 10, 1), Lot.of("golden_apple", 1, 12, 2), Lot.of("spyglass", 1, 8, 1));
		};
	}

	/** Dwarves cannot grow it, humans cannot dig it up, and elves will not hear of felled trees. */
	private static List<Lot> missing(String race) {
		return switch (race) {
			case "DWARF" -> List.of(Lot.of("wheat", 20, 1, 8), Lot.of("bread", 12, 1, 8), Lot.of("leather", 6, 1, 6), Lot.of("oak_log", 24, 1, 8),
				Lot.of("white_wool", 14, 1, 6), Lot.of("cooked_beef", 8, 1, 6), Lot.of("paper", 24, 1, 6));
			case "ELF" -> List.of(Lot.of("glass", 24, 1, 8), Lot.of("pumpkin", 6, 1, 8), Lot.of("melon", 4, 1, 8), Lot.of("gold_ingot", 3, 1, 6),
				Lot.of("white_wool", 14, 1, 6), Lot.of("clay_ball", 16, 1, 6));
			default -> List.of(Lot.of("iron_ingot", 4, 1, 8), Lot.of("coal", 15, 1, 8), Lot.of("gold_ingot", 3, 1, 6), Lot.of("stone_bricks", 48, 1, 8),
				Lot.of("lantern", 5, 1, 6), Lot.of("oak_log", 24, 1, 8), Lot.of("carrot", 22, 1, 8));
		};
	}
}
