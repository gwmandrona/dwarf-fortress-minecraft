package io.github.gwmandrona.dfworlds.model;

/**
 * One tile of the world map.
 *
 * @param evilness   0 to 100. Below 33 is good and from 66 is evil.
 * @param savagery   0 to 100. Below 33 is calm and from 66 is savage.
 * @param elevation  Dwarf Fortress height. Below 100 is ocean and from 150 is mountain.
 * @param volcanism  0 to 100
 * @param riverDirs  the sides a river crosses, from the RIVER_ constants
 */
public record WorldTile(int x, int y, Biome biome, int evilness, int savagery, int elevation,
		boolean lake, boolean river, boolean road, int volcanism, Peak peak, int riverDirs) {
	public static final int RIVER_NORTH = 1;
	public static final int RIVER_SOUTH = 2;
	public static final int RIVER_WEST = 4;
	public static final int RIVER_EAST = 8;

	public enum Peak { NONE, MOUNTAIN, VOLCANO }

	public boolean isEvil() {
		return evilness >= 66;
	}

	public boolean isGood() {
		return evilness < 33;
	}

	public boolean isSavage() {
		return savagery >= 66;
	}
}
