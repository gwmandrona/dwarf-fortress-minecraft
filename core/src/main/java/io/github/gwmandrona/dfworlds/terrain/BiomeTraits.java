package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.model.Biome;

/** The broad kind and climate of each Dwarf Fortress biome. The export has no temperature, so climate comes from here. */
final class BiomeTraits {
	enum Kind { MOUNTAIN, ICE, PLAIN, WETLAND, FOREST, DESERT, OCEAN, LAKE }

	enum Climate { COLD, TEMPERATE, TROPICAL }

	private static final Kind[] KINDS = new Kind[Biome.values().length];
	private static final Climate[] CLIMATES = new Climate[Biome.values().length];

	static {
		for (Biome biome : Biome.values()) {
			String name = biome.name();
			String group = name.contains("_") ? name.substring(0, name.indexOf('_')) : name;
			KINDS[biome.ordinal()] = switch (group) {
				case "MOUNTAIN" -> Kind.MOUNTAIN;
				case "GLACIER" -> Kind.ICE;
				case "SWAMP", "MARSH" -> Kind.WETLAND;
				case "FOREST" -> Kind.FOREST;
				case "DESERT" -> Kind.DESERT;
				case "OCEAN" -> Kind.OCEAN;
				case "POOL", "LAKE" -> Kind.LAKE;
				default -> Kind.PLAIN;
			};
			CLIMATES[biome.ordinal()] = switch (biome) {
				case GLACIER, TUNDRA, FOREST_TAIGA, OCEAN_ARCTIC -> Climate.COLD;
				case DESERT_BADLAND, DESERT_ROCK, DESERT_SAND, SWAMP_MANGROVE -> Climate.TROPICAL;
				default -> name.contains("TROPICAL") ? Climate.TROPICAL : Climate.TEMPERATE;
			};
		}
	}

	private BiomeTraits() {
	}

	static Kind kind(Biome biome) {
		return KINDS[biome.ordinal()];
	}

	static Climate climate(Biome biome) {
		return CLIMATES[biome.ordinal()];
	}
}
