package io.github.gwmandrona.dfworlds.living;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** What someone in a strange mood can ask for. Any item of the kind will do, as in Dwarf Fortress. */
public enum Ingredient {
	METAL("metal bars", "shining bars", 4, 8, "encircled with bands of", "iron_ingot", "iron", "gold_ingot", "gold", "copper_ingot", "copper", "netherite_ingot", "netherite",
		"dfworlds:bronze_ingot", "bronze", "dfworlds:steel_ingot", "steel", "dfworlds:adamantine_wafer", "adamantine"),
	STONE("rock", "a quarry", 12, 24, "menaces with spikes of", "stone", "stone", "cobblestone", "stone", "granite", "granite", "diorite", "diorite", "andesite", "andesite",
		"deepslate", "slate", "cobbled_deepslate", "slate", "tuff", "tuff", "calcite", "calcite", "basalt", "basalt", "blackstone", "blackstone", "sandstone", "sandstone",
		"obsidian", "obsidian"),
	WOOD("wood logs", "a forest", 8, 16, "encircled with bands of", "oak_log", "oak", "spruce_log", "spruce", "birch_log", "birch", "jungle_log", "jungle wood",
		"acacia_log", "acacia", "dark_oak_log", "dark oak", "mangrove_log", "mangrove", "cherry_log", "cherry", "pale_oak_log", "pale oak"),
	GEM("rough gems", "glittering stones", 3, 5, "encrusted with", "diamond", "diamond", "emerald", "emerald", "amethyst_shard", "amethyst", "lapis_lazuli", "lapis lazuli",
		"quartz", "quartz"),
	BONE("bones", "skeletons", 6, 10, "menaces with spikes of", "bone", "bone"),
	LEATHER("tanned hides", "stacked leather", 5, 9, "adorned with hanging rings of", "leather", "leather", "rabbit_hide", "rabbit leather"),
	CLOTH("cloth", "stacked cloth", 6, 12, "decorated with", "white_wool", "wool", "orange_wool", "orange wool", "magenta_wool", "magenta wool", "light_blue_wool", "light blue wool",
		"yellow_wool", "yellow wool", "lime_wool", "lime wool", "pink_wool", "pink wool", "gray_wool", "gray wool", "light_gray_wool", "light gray wool", "cyan_wool", "cyan wool",
		"purple_wool", "purple wool", "blue_wool", "blue wool", "brown_wool", "brown wool", "green_wool", "green wool", "red_wool", "red wool", "black_wool", "black wool",
		"string", "silk"),
	GLASS("raw glass", "something clear", 6, 12, "studded with", "glass", "clear glass"),
	/** Only for the macabre. */
	REMAINS("things... certain things", "things best left alone", 3, 6, "decorated with", "rotten_flesh", "sinew", "spider_eye", "spider eyes", "feather", "feathers");

	private final String words;
	private final String sketch;
	private final int fewest;
	private final int most;
	private final String adorns;
	/** Item id, without a namespace for Minecraft's own, to what the finished piece is said to be made of. */
	private final Map<String, String> materials = new LinkedHashMap<>();

	Ingredient(String words, String sketch, int fewest, int most, String adorns, String... materials) {
		this.words = words;
		this.sketch = sketch;
		this.fewest = fewest;
		this.most = most;
		this.adorns = adorns;
		for (int i = 0; i < materials.length; i += 2) this.materials.put(materials[i], materials[i + 1]);
	}

	/** What people call it, such as "metal bars". */
	public String words() { return words; }
	/** What someone draws who will not speak. */
	String sketch() { return sketch; }
	/** The least and the most that anyone needs to make something out of it. */
	int fewest() { return fewest; }
	int most() { return most; }
	/** How it looks on something made of another material, such as "encrusted with". */
	String adorns() { return adorns; }

	/** Item ids that will do, the most common first. */
	public List<String> items() { return List.copyOf(materials.keySet()); }

	/** What a finished piece made of this item is said to be made of, or empty if the item will not do. */
	public Optional<String> materialOf(String item) { return Optional.ofNullable(materials.get(item)); }
}
