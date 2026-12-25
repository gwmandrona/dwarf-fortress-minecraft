package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.terrain.BiomeTraits.Climate;
import java.util.List;
import java.util.stream.Stream;

/** DF biome, savagery and alignment to a vanilla Minecraft biome. */
final class BiomeMapper {
	/** Every biome the terrain can use. */
	static final List<String> ALL = Stream.of(
		"badlands", "bamboo_jungle", "beach", "birch_forest", "cherry_grove", "dark_forest",
		"deep_frozen_ocean", "deep_lukewarm_ocean", "deep_ocean", "desert", "dripstone_caves",
		"eroded_badlands", "flower_forest", "forest", "frozen_ocean", "frozen_peaks", "frozen_river",
		"grove", "ice_spikes", "jagged_peaks", "jungle", "lush_caves", "mangrove_swamp", "meadow", "ocean",
		"old_growth_birch_forest", "old_growth_pine_taiga", "old_growth_spruce_taiga", "pale_garden",
		"plains", "river", "savanna", "snowy_beach", "snowy_plains", "snowy_slopes", "snowy_taiga",
		"sparse_jungle", "stony_peaks", "sunflower_plains", "swamp", "taiga", "warm_ocean",
		"windswept_forest", "windswept_hills", "windswept_savanna")
		.map(id -> "minecraft:" + id).toList();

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

	/** The same for land that turned evil after the export, or was healed. Plains and swamps look alike whatever they are, so here they turn pale. */
	static String changed(Biome biome, int evilness, int savagery) {
		String usual = land(biome, 50, savagery), now = land(biome, evilness, savagery);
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
