package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.terrain.BiomeTraits.Climate;
import java.util.List;
import java.util.stream.Stream;

/** DF biome, savagery and alignment to a vanilla Minecraft biome. */
final class BiomeMapper {
	/** Every biome the terrain can use. */
	static final List<String> ALL = Stream.of(
		"badlands", "bamboo_jungle", "beach", "birch_forest", "cherry_grove", "cold_ocean", "dappled_forest", "dark_forest", "deep_cold_ocean", "deep_dark",
		"deep_frozen_ocean", "deep_lukewarm_ocean", "deep_ocean", "desert", "dripstone_caves",
		"eroded_badlands", "flower_forest", "forest", "frozen_ocean", "frozen_peaks", "frozen_river",
		"grove", "ice_caves", "ice_spikes", "jagged_peaks", "jungle", "lukewarm_ocean", "lush_caves", "mangrove_swamp", "meadow", "mushroom_fields", "ocean",
		"old_growth_birch_forest", "old_growth_pine_taiga", "old_growth_spruce_taiga", "pale_garden",
		"plains", "river", "savanna", "savanna_plateau", "snowy_beach", "snowy_plains", "snowy_slopes", "snowy_taiga",
		"sparse_jungle", "stony_peaks", "stony_shore", "sulfur_caves", "sunflower_plains", "swamp", "taiga", "warm_ocean",
		"windswept_forest", "windswept_gravelly_hills", "windswept_hills", "windswept_savanna", "wooded_badlands")
		.map(id -> "minecraft:" + id).toList();
	/** Those that came with {@link Relief}. */
	private static final List<String> LATER = Stream.of("cold_ocean", "dappled_forest", "deep_cold_ocean", "deep_dark", "ice_caves", "lukewarm_ocean", "mushroom_fields",
		"savanna_plateau", "stony_shore", "sulfur_caves", "windswept_gravelly_hills", "wooded_badlands").map(id -> "minecraft:" + id).toList();

	/** The biomes of one way of making land. Which there are decides how Minecraft rolls its dice for plants, so older land keeps its own. */
	static List<String> of(int land) {
		return land == DfTerrain.FIRST_LAND ? ALL.stream().filter(id -> !LATER.contains(id)).toList() : ALL;
	}

	private BiomeMapper() {
	}

	static String land(Biome biome, int evilness, int savagery) {
		boolean good = evilness <= 32;
		boolean evil = evilness >= 66;
		boolean savage = savagery >= 66;
		String id = switch (biome) {
			case GLACIER -> savage ? "ice_spikes" : "snowy_plains";
			case TUNDRA -> "snowy_plains";
			case FOREST_TAIGA -> evil ? "pale_garden" : savage ? "old_growth_pine_taiga" : "snowy_taiga";
			case FOREST_TEMPERATE_CONIFER -> evil ? "pale_garden" : savage ? "old_growth_spruce_taiga" : "taiga";
			case FOREST_TEMPERATE_BROADLEAF ->
					evil ? "pale_garden" : good ? "flower_forest" : savage ? "dark_forest" : "forest";
			case FOREST_TROPICAL_CONIFER -> evil ? "pale_garden" : savage ? "old_growth_birch_forest" : "birch_forest";
			case FOREST_TROPICAL_DRY_BROADLEAF -> evil ? "dark_forest" : savage ? "jungle" : "sparse_jungle";
			case FOREST_TROPICAL_MOIST_BROADLEAF -> evil ? "dark_forest" : savage ? "bamboo_jungle" : "jungle";
			case GRASSLAND_TEMPERATE -> good ? "sunflower_plains" : "plains";
			case SAVANNA_TEMPERATE -> good ? "meadow" : "plains";
			case SHRUBLAND_TEMPERATE -> savage ? "windswept_forest" : "windswept_hills";
			case GRASSLAND_TROPICAL, SAVANNA_TROPICAL -> "savanna";
			case SHRUBLAND_TROPICAL -> savage ? "windswept_savanna" : "savanna";
			case DESERT_BADLAND -> savage ? "eroded_badlands" : "badlands";
			case DESERT_ROCK -> "badlands";
			case DESERT_SAND -> "desert";
			default -> switch (BiomeTraits.kind(biome)) {
				case WETLAND -> BiomeTraits.climate(biome) == Climate.TROPICAL ? "mangrove_swamp" : "swamp";
				case MOUNTAIN -> "windswept_hills";
				default -> "plains";
			};
		};
		return "minecraft:" + id;
	}

	/**
	 * The same for {@link Relief}'s land, where no biome covers a whole region: there are clearings, groves and copses.
	 *
	 * @param variety from about -1 to 1, slowly changing from place to place
	 * @param raised  how far the ground stands above the height of its tile
	 */
	static String varied(Biome biome, int evilness, int savagery, double variety, double raised) {
		boolean good = evilness <= 32;
		boolean savage = savagery >= 66;
		String id = evilness >= 66 ? null : switch (biome) {
			case GLACIER -> savage ? variety > -0.35 ? "ice_spikes" : null : variety > 0.45 ? "ice_spikes" : null;
			case TUNDRA -> variety > 0.6 ? "snowy_taiga" : null;
			case FOREST_TAIGA -> savage ? variety < -0.45 ? "old_growth_spruce_taiga" : null : variety < -0.6 ? "snowy_plains" : variety > 0.55 ? "old_growth_pine_taiga" : null;
			case FOREST_TEMPERATE_CONIFER -> savage ? variety < -0.35 ? "old_growth_pine_taiga" : null : variety > 0.4 ? "old_growth_spruce_taiga" : variety < -0.65 ? "meadow" : null;
			case FOREST_TEMPERATE_BROADLEAF -> good ? variety > 0.5 ? "cherry_grove" : variety < -0.45 ? "birch_forest" : null
				: savage ? variety < -0.4 ? "old_growth_birch_forest" : variety > 0.6 ? "dappled_forest" : null
				: variety < -0.6 ? "plains" : variety < -0.22 ? "birch_forest" : variety > 0.32 ? "dappled_forest" : null;
			case FOREST_TROPICAL_CONIFER -> variety > 0.4 ? "forest" : null;
			case FOREST_TROPICAL_DRY_BROADLEAF -> variety < -0.5 ? "savanna" : variety > 0.45 ? "jungle" : null;
			case FOREST_TROPICAL_MOIST_BROADLEAF -> variety > 0.4 ? "bamboo_jungle" : variety < -0.5 ? "sparse_jungle" : savage ? "jungle" : null;
			case GRASSLAND_TEMPERATE -> variety > 0.62 ? good ? "flower_forest" : "forest" : variety < -0.55 ? "meadow" : null;
			case SAVANNA_TEMPERATE -> variety > 0.55 ? "birch_forest" : null;
			case SHRUBLAND_TEMPERATE -> variety > 0.3 ? "windswept_forest" : variety < -0.4 ? "windswept_gravelly_hills" : "windswept_hills";
			case SAVANNA_TROPICAL, GRASSLAND_TROPICAL -> raised > 13 ? "savanna_plateau" : null;
			case SHRUBLAND_TROPICAL -> raised > 13 ? "savanna_plateau" : variety > 0.4 ? "windswept_savanna" : null;
			case DESERT_ROCK, DESERT_BADLAND -> raised > 12 ? "wooded_badlands" : savage || variety > 0.35 ? "eroded_badlands" : "badlands";
			default -> null;
		};
		return id == null ? land(biome, evilness, savagery) : "minecraft:" + id;
	}

	/** A few trees in the open. Land that has enough of them, or none at all, stays as it is. */
	static String grove(Biome biome, int evilness, int savagery, double variety, double raised) {
		String id = evilness >= 66 ? null : switch (biome) {
			case GRASSLAND_TEMPERATE, SAVANNA_TEMPERATE -> evilness <= 32 ? variety > 0 ? "cherry_grove" : "flower_forest" : variety > 0.25 ? "birch_forest" : variety < -0.25 ? "dappled_forest" : "forest";
			case SHRUBLAND_TEMPERATE -> "windswept_forest";
			case GRASSLAND_TROPICAL, SAVANNA_TROPICAL, SHRUBLAND_TROPICAL -> variety > 0 ? "sparse_jungle" : "forest";
			case TUNDRA -> "snowy_taiga";
			default -> null;
		};
		return id == null ? varied(biome, evilness, savagery, variety, raised) : "minecraft:" + id;
	}

	/** The slopes of a range from its foot up: woods, meadows, bare rock and snow, each at a height that follows the climate. */
	static String slope(int groundY, double snowLine, double[] mix, double variety, int evilness) {
		double below = snowLine - groundY;
		double heat = mix[Relief.HEAT];
		double wet = mix[Relief.WET];
		boolean good = evilness <= 32;
		String id;
		if (below < -38) {
			id = mix[Relief.SHARP] > 0.45 ? "jagged_peaks" : "frozen_peaks";
		} else if (below < 0) {
			id = "snowy_slopes";
		} else if (below < 34 + 18 * variety && heat > 0.3) {
			id = "stony_peaks";
		} else if (heat < 0.3) {
			id = below < 30 ? "grove" : evilness >= 66 ? "pale_garden" : variety > 0 ? "snowy_taiga" : "taiga";
		} else if (below < 72 + 20 * variety) {
			// High pastures, above the trees.
			id = good ? variety > -0.2 ? "cherry_grove" : "meadow" : wet > 0.8 && heat > 0.75 ? "sparse_jungle" : wet < 0.3 && heat > 0.6 ? "savanna_plateau" : "meadow";
		} else if (evilness >= 66) {
			id = "pale_garden";
		} else if (heat > 0.7) {
			id = wet > 0.6 ? variety > 0.3 ? "bamboo_jungle" : "jungle" : wet > 0.28 ? variety > 0 ? "windswept_savanna" : "savanna_plateau" : variety > 0 ? "wooded_badlands" : "savanna_plateau";
		} else if (groundY < 122) {
			id = variety > 0.25 ? "windswept_forest" : variety < -0.4 ? "windswept_gravelly_hills" : heat < 0.45 ? "taiga" : good ? "flower_forest" : "windswept_hills";
		} else {
			id = heat < 0.47 ? variety < -0.3 ? "meadow" : "old_growth_spruce_taiga" : variety < 0 ? "meadow" : good ? "cherry_grove" : variety > 0.5 ? "birch_forest" : "dappled_forest";
		}
		return "minecraft:" + id;
	}

	static String sea(double heat, int depth) {
		boolean deep = depth > 22;
		return "minecraft:" + (heat < 0.2 ? deep ? "deep_frozen_ocean" : "frozen_ocean" : heat < 0.44 ? deep ? "deep_cold_ocean" : "cold_ocean"
			: heat < 0.66 ? deep ? "deep_ocean" : "ocean" : heat < 0.78 ? deep ? "deep_lukewarm_ocean" : "lukewarm_ocean" : deep ? "deep_lukewarm_ocean" : "warm_ocean");
	}

	/** The same for land that turned evil after the export, or was healed. Plains and swamps look alike whatever they are, so here they turn pale. */
	static String changed(Biome biome, int evilness, int savagery) {
		return changed(biome, evilness, land(biome, 50, savagery), land(biome, evilness, savagery));
	}

	static String changed(Biome biome, int evilness, String usual, String now) {
		BiomeTraits.Kind kind = BiomeTraits.kind(biome);
		return evilness >= 66 && now.equals(usual) && (kind == BiomeTraits.Kind.PLAIN && biome != Biome.TUNDRA || kind == BiomeTraits.Kind.WETLAND) ? "minecraft:pale_garden" : now;
	}

	static String mountain(int groundY, Climate climate, int evilness, int savagery) {
		int snowLine = climate == Climate.COLD ? 120 : climate == Climate.TEMPERATE ? 195 : 235;
		String id;
		if (groundY >= snowLine + 35) {
			id = savagery >= 66 ? "jagged_peaks" : "frozen_peaks";
		} else if (groundY >= snowLine) {
			id = "snowy_slopes";
		} else if (groundY >= snowLine - 45) {
			id = "stony_peaks";
		} else {
			id = evilness <= 32 ? "cherry_grove" : climate == Climate.COLD ? "grove" : "meadow";
		}
		return "minecraft:" + id;
	}

	static String ocean(Climate climate, int depth) {
		boolean deep = depth > 22;
		return "minecraft:" + switch (climate) {
			case COLD -> deep ? "deep_frozen_ocean" : "frozen_ocean";
			case TEMPERATE -> deep ? "deep_ocean" : "ocean";
			case TROPICAL -> deep ? "deep_lukewarm_ocean" : "warm_ocean";
		};
	}

	static String beach(Climate climate) {
		return climate == Climate.COLD ? "minecraft:snowy_beach" : "minecraft:beach";
	}

	static String river(Climate climate) {
		return climate == Climate.COLD ? "minecraft:frozen_river" : "minecraft:river";
	}
}
