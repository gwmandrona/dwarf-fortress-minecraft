package io.github.gwmandrona.dfworlds.machine;

import java.util.HashMap;
import java.util.Map;

/** What a millstone makes of things. Items are Minecraft ids without the namespace. */
public final class Grinding {
	/** @param count how many come of one */
	public record Flour(String item, int count) {
	}

	private static final Map<String, Flour> RECIPES = new HashMap<>();

	static {
		add("cobblestone", "gravel", 1);
		add("cobbled_deepslate", "gravel", 1);
		add("gravel", "sand", 1);
		add("sandstone", "sand", 4);
		add("red_sandstone", "red_sand", 4);
		// A crafting table gives 3.
		add("bone", "bone_meal", 5);
		add("bone_block", "bone_meal", 12);
		// A crafting table gives 2.
		add("blaze_rod", "blaze_powder", 3);
		add("sugar_cane", "sugar", 2);
		add("beetroot", "red_dye", 2);
		add("cocoa_beans", "brown_dye", 2);
		add("lapis_lazuli", "blue_dye", 2);
		add("ink_sac", "black_dye", 2);
		add("wither_rose", "black_dye", 3);
		for (String flower : new String[] {"poppy", "red_tulip"}) add(flower, "red_dye", 3);
		for (String flower : new String[] {"azure_bluet", "oxeye_daisy", "white_tulip"}) add(flower, "light_gray_dye", 3);
		add("dandelion", "yellow_dye", 3);
		add("blue_orchid", "light_blue_dye", 3);
		add("allium", "magenta_dye", 3);
		add("orange_tulip", "orange_dye", 3);
		add("torchflower", "orange_dye", 3);
		add("pink_tulip", "pink_dye", 3);
		add("cornflower", "blue_dye", 3);
		add("lily_of_the_valley", "white_dye", 3);
		add("sunflower", "yellow_dye", 5);
		add("rose_bush", "red_dye", 5);
		add("peony", "pink_dye", 5);
		add("lilac", "magenta_dye", 5);
		add("cactus", "green_dye", 2);
	}

	private Grinding() {
	}

	private static void add(String from, String to, int count) {
		RECIPES.put(from, new Flour(to, count));
	}

	/** Null if it is nothing for a millstone. */
	public static Flour of(String item) {
		return RECIPES.get(item);
	}

	public static Map<String, Flour> all() {
		return Map.copyOf(RECIPES);
	}
}
