package io.github.gwmandrona.dfworlds.terrain;

/** Every block the terrain places, with its Minecraft id. The Minecraft side turns this into block states once. */
public enum Block {
	AIR("air"), WATER("water"), LAVA("lava"), BEDROCK("bedrock"),
	GRASS("grass_block"), DIRT("dirt"), COARSE_DIRT("coarse_dirt"), PODZOL("podzol"), MUD("mud"), PACKED_MUD("packed_mud"),
	SAND("sand"), SANDSTONE("sandstone"), RED_SAND("red_sand"), TERRACOTTA("terracotta"),
	GRAVEL("gravel"), CLAY("clay"), SNOW("snow_block"), PACKED_ICE("packed_ice"),
	ROAD("dirt_path"), BRIDGE("oak_planks"),
	STONE("stone"), LIMESTONE("dripstone_block"), CHALK("calcite"),
	ANDESITE("andesite"), BASALT("smooth_basalt"), TUFF("tuff"),
	SLATE("deepslate"), GRANITE("granite"), DIORITE("diorite"), GABBRO("blackstone"),
	MAGMA("magma_block"), OBSIDIAN("obsidian"),
	MOSS("moss_block"), MYCELIUM("mycelium"), CRIMSON_NYLIUM("crimson_nylium"),
	MUSHROOM_STEM("mushroom_stem"), RED_CAP("red_mushroom_block"), BROWN_CAP("brown_mushroom_block"),
	CRIMSON_STEM("crimson_stem"), WART_CAP("nether_wart_block"), GLOWING_CAP("shroomlight"),
	SOUL_SOIL("soul_soil"), DEAD_WOOD("dark_oak_log"), TENDRILS("crimson_roots"), EYEBALLS("open_eyeblossom"),
	FEATHER_WOOD("birch_log"), FEATHER_LEAVES("flowering_azalea_leaves"), SUN_FLOWER("torchflower"), BUBBLE_BULB("blue_orchid"),
	COAL_ORE("coal_ore"), IRON_ORE("iron_ore"), COPPER_ORE("copper_ore"), GOLD_ORE("gold_ore"),
	REDSTONE_ORE("redstone_ore"), LAPIS_ORE("lapis_ore"), EMERALD_ORE("emerald_ore"),
	DIAMOND_ORE("diamond_ore"), DEEP_COAL_ORE("deepslate_coal_ore"),
	DEEP_IRON_ORE("deepslate_iron_ore"), DEEP_COPPER_ORE("deepslate_copper_ore"), DEEP_GOLD_ORE("deepslate_gold_ore"),
	DEEP_REDSTONE_ORE("deepslate_redstone_ore"), DEEP_LAPIS_ORE("deepslate_lapis_ore"),
	DEEP_DIAMOND_ORE("deepslate_diamond_ore"), DEEP_EMERALD_ORE("deepslate_emerald_ore"),
	/** The mod's own ores. */
	TIN_ORE("dfworlds:tin_ore"), DEEP_TIN_ORE("dfworlds:deepslate_tin_ore"), ADAMANTINE("dfworlds:adamantine_ore"),
	ZINC_ORE("dfworlds:zinc_ore"), DEEP_ZINC_ORE("dfworlds:deepslate_zinc_ore"), NICKEL_ORE("dfworlds:nickel_ore"), DEEP_NICKEL_ORE("dfworlds:deepslate_nickel_ore"),
	BISMUTH_ORE("dfworlds:bismuth_ore"), DEEP_BISMUTH_ORE("dfworlds:deepslate_bismuth_ore"), SILVER_ORE("dfworlds:silver_ore"), DEEP_SILVER_ORE("dfworlds:deepslate_silver_ore"),
	LEAD_ORE("dfworlds:lead_ore"), DEEP_LEAD_ORE("dfworlds:deepslate_lead_ore"), PLATINUM_ORE("dfworlds:platinum_ore"), DEEP_PLATINUM_ORE("dfworlds:deepslate_platinum_ore"),
	/** What stood in for adamantine before the mod had any. No new land has it. */
	OLD_ADAMANTINE("ancient_debris"),
	SOUL_FIRE("soul_fire"), CRYING_OBSIDIAN("crying_obsidian"), EERIE_GLOW("pearlescent_froglight"),
	/** What came later to the caverns. */
	FUNGIWOOD("stripped_bamboo_block"), FUNGIWOOD_SHELF("honeycomb_block"), SPORE_WOOD("warped_stem"), SPORE_CAP("warped_wart_block"), SPORES("spore_blossom"),
	TUBE("purpur_pillar"), COLD_CAP("blue_ice"), BLACK_CAP("sculk"), THORN_WOOD("stripped_mangrove_log"),
	/** The mod's own cavern plants. */
	PLUMP_HELMET("dfworlds:plump_helmet"), CAVE_WHEAT("dfworlds:cave_wheat"), SWEET_POD("dfworlds:sweet_pod"), PIG_TAIL("dfworlds:pig_tail"),
	DIMPLE_CUP("dfworlds:dimple_cup"), QUARRY_BUSH("dfworlds:quarry_bush"),
	/** What came with cliffs, waterfalls and weather on the mountains. */
	WATERFALL("water"), WATERFALL_TOP("water"), COBBLESTONE("cobblestone"), MOSSY_COBBLESTONE("mossy_cobblestone"), SNOW_COVER("snow"), POWDER_SNOW("powder_snow"),
	COARSE_BASALT("basalt"), RED_SANDSTONE("red_sandstone"), ICE("ice"), BLUE_ICE("blue_ice");

	public final String id;

	/** Ores that came to the mod after tin and adamantine. */
	boolean isLateOre() {
		return compareTo(ZINC_ORE) >= 0 && compareTo(DEEP_PLATINUM_ORE) <= 0;
	}

	Block(String name) {
		id = name.contains(":") ? name : "minecraft:" + name;
	}
}
