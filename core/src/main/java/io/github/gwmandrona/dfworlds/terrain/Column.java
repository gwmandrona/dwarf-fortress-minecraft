package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.model.Biome;

/**
 * One block column of the finished surface.
 *
 * @param groundY  Y of the topmost solid block
 * @param waterY   Y of the topmost water block, or {@link #DRY}
 * @param tileX    DF world tile this column belongs to, always on the map
 * @param tileY    DF world tile this column belongs to, always on the map
 * @param dfBiome  DF biome of that tile (its nearest land biome where the coast bulges out of an ocean tile)
 * @param biome    Minecraft biome id for the surface
 * @param feature  what the column is part of
 */
public record Column(int groundY, int waterY, int tileX, int tileY, Biome dfBiome, String biome, Feature feature) {
	public static final int DRY = Integer.MIN_VALUE;

	public enum Feature { LAND, BEACH, OCEAN, LAKE, RIVER, ROAD, BRIDGE, CRATER, POND }

	public boolean isWater() {
		return waterY != DRY;
	}

	/** Y of the first block above both ground and water, where a walker or a building stands. */
	public int surfaceY() {
		return Math.max(groundY, waterY) + 1;
	}
}
