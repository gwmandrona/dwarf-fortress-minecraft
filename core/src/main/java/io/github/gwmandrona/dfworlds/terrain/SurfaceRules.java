package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.terrain.BiomeTraits.Climate;

/** Soil, sand, snow, water, roads and bridges on top of the rock. */
final class SurfaceRules {
	private SurfaceRules() {
	}

	static void paint(Column column, Climate climate, double patch, Block[] out) {
		int ground = column.groundY();
		switch (column.feature()) {
			case OCEAN -> {
				layer(out, ground, climate == Climate.TROPICAL || ground > 48 ? Block.SAND : Block.GRAVEL, 3);
				put(out, ground - 3, Block.SANDSTONE);
			}
			case LAKE, RIVER, BRIDGE -> layer(out, ground, patch > 0.35 ? Block.CLAY : patch > -0.2 ? Block.GRAVEL : Block.DIRT, 2);
			case BEACH -> {
				layer(out, ground, Block.SAND, 4);
				put(out, ground - 4, Block.SANDSTONE);
			}
			case ROAD -> {
				layer(out, ground, Block.DIRT, 3);
				put(out, ground, Block.ROAD);
			}
			case CRATER -> {
			}
			case LAND -> land(column, patch, out);
		}
		for (int y = ground + 1; y <= column.waterY(); y++) {
			put(out, y, Block.WATER);
		}
		if (column.feature() == Column.Feature.BRIDGE) {
			put(out, column.waterY() + 1, Block.BRIDGE);
		}
	}

	private static void land(Column column, double patch, Block[] out) {
		int ground = column.groundY();
		// A cave entrance leaves nothing here to cover.
		if (out[ground - DfTerrain.MIN_Y] == Block.AIR) {
			return;
		}
		switch (column.biome().substring("minecraft:".length())) {
			case "desert" -> {
				layer(out, ground, Block.SAND, 4);
				layer(out, ground - 4, Block.SANDSTONE, 6);
			}
			case "badlands", "eroded_badlands" -> {
				layer(out, ground, Block.RED_SAND, 2);
				layer(out, ground - 2, Block.TERRACOTTA, 14);
			}
			case "stony_peaks" -> {
			}
			case "snowy_slopes", "frozen_peaks", "jagged_peaks" -> layer(out, ground, Block.SNOW, 3);
			case "ice_spikes" -> {
				layer(out, ground, Block.SNOW, 2);
				layer(out, ground - 2, Block.PACKED_ICE, 8);
			}
			case "mangrove_swamp" -> layer(out, ground, Block.MUD, 4);
			case "old_growth_pine_taiga", "old_growth_spruce_taiga" -> soil(out, ground, patch > 0.1 ? Block.PODZOL : Block.GRASS);
			case "windswept_hills", "windswept_forest" -> {
				if (patch < 0.4) {
					soil(out, ground, Block.GRASS);
				}
			}
			case "savanna", "windswept_savanna" -> soil(out, ground, patch > 0.5 ? Block.COARSE_DIRT : Block.GRASS);
			default -> soil(out, ground, Block.GRASS);
		}
	}

	private static void soil(Block[] out, int ground, Block top) {
		layer(out, ground, Block.DIRT, 4);
		put(out, ground, top);
	}

	/** Replaces the top solid blocks, leaving any opening as it is. */
	private static void layer(Block[] out, int top, Block block, int depth) {
		for (int y = top; y > top - depth; y--) {
			if (out[y - DfTerrain.MIN_Y] != Block.AIR) {
				put(out, y, block);
			}
		}
	}

	private static void put(Block[] out, int y, Block block) {
		out[y - DfTerrain.MIN_Y] = block;
	}
}
