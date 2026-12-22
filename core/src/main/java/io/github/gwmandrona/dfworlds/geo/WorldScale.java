package io.github.gwmandrona.dfworlds.geo;

import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Site;

/**
 * Converts between world tiles and Minecraft blocks. Terrain and towns must both use this, or they will not line up.
 * The middle of the map is at block 0, 0. North is towards smaller z in Minecraft and smaller y in Dwarf Fortress.
 */
public record WorldScale(int widthTiles, int heightTiles, int blocksPerTile) {
	/** At this scale each sixteenth of a world tile, the unit of site bounds, is exactly one chunk. */
	public static final int DEFAULT_BLOCKS_PER_TILE = 256;

	/** A block area, with inclusive corners. */
	public record Area(int minX, int minZ, int maxX, int maxZ) {
	}

	public WorldScale {
		if (blocksPerTile < 16 || blocksPerTile % 16 != 0) {
			throw new IllegalArgumentException("blocksPerTile must be a multiple of 16");
		}
	}

	public static WorldScale of(DfWorld world) {
		return new WorldScale(world.width(), world.height(), DEFAULT_BLOCKS_PER_TILE);
	}

	/** The west edge of a tile. */
	public int blockX(int tileX) {
		return (tileX - widthTiles / 2) * blocksPerTile;
	}

	/** The north edge of a tile. */
	public int blockZ(int tileY) {
		return (tileY - heightTiles / 2) * blocksPerTile;
	}

	/** Position in tiles, with the fraction showing where in the tile the block is. */
	public double tileX(int blockX) {
		return (double) blockX / blocksPerTile + widthTiles / 2;
	}

	public double tileY(int blockZ) {
		return (double) blockZ / blocksPerTile + heightTiles / 2;
	}

	public Coord tileAt(int blockX, int blockZ) {
		return new Coord(Math.floorDiv(blockX, blocksPerTile) + widthTiles / 2,
			Math.floorDiv(blockZ, blocksPerTile) + heightTiles / 2);
	}

	/** The blocks a site covers. A site without bounds gets the middle quarter of its tile. */
	public Area areaOf(Site site) {
		int unit = blocksPerTile / 16;
		Site.Bounds bounds = site.bounds();
		if (bounds == null) {
			int x = site.coord().x() * 16 + 6;
			int y = site.coord().y() * 16 + 6;
			bounds = new Site.Bounds(x, y, x + 3, y + 3);
		}
		int originX = blockX(0);
		int originZ = blockZ(0);
		return new Area(originX + bounds.minX() * unit, originZ + bounds.minY() * unit,
			originX + (bounds.maxX() + 1) * unit - 1, originZ + (bounds.maxY() + 1) * unit - 1);
	}
}
