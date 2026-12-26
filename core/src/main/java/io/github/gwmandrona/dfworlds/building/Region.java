package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.model.Biome;

/** What grows, and so what people build with, around a place. */
public enum Region {
	OAK, DARK_OAK, SPRUCE, BIRCH, ACACIA, JUNGLE, MANGROVE, SAND, BADLANDS;

	public static Region of(Biome biome) {
		return switch (biome) {
			case MOUNTAIN, GLACIER, TUNDRA, FOREST_TAIGA, FOREST_TEMPERATE_CONIFER, OCEAN_ARCTIC -> SPRUCE;
			case FOREST_TEMPERATE_BROADLEAF, SWAMP_TEMPERATE_FRESHWATER, SWAMP_TEMPERATE_SALTWATER -> DARK_OAK;
			case SHRUBLAND_TEMPERATE -> BIRCH;
			case SAVANNA_TEMPERATE, SAVANNA_TROPICAL, SHRUBLAND_TROPICAL, GRASSLAND_TROPICAL, FOREST_TROPICAL_DRY_BROADLEAF -> ACACIA;
			case FOREST_TROPICAL_CONIFER, FOREST_TROPICAL_MOIST_BROADLEAF -> JUNGLE;
			case SWAMP_TROPICAL_FRESHWATER, SWAMP_TROPICAL_SALTWATER, SWAMP_MANGROVE, MARSH_TROPICAL_FRESHWATER, MARSH_TROPICAL_SALTWATER -> MANGROVE;
			case DESERT_SAND, DESERT_ROCK -> SAND;
			case DESERT_BADLAND -> BADLANDS;
			default -> OAK;
		};
	}

	/** Where it hardly rains, roofs are flat and people sit on them in the evening. */
	public boolean isDry() { return this == SAND || this == BADLANDS; }
}
