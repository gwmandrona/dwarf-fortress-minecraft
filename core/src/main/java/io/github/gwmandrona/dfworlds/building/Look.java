package io.github.gwmandrona.dfworlds.building;

/**
 * How a building looks, apart from its size.
 *
 * @param wealth 0 for a hamlet, 1 for a village and 2 for a town
 * @param taste  any number. It decides everything that differs from house to house.
 */
public record Look(Culture culture, Region region, Kind kind, int wealth, int taste) {
	/** One of so many ways to do something. Each salt gives another answer. */
	public int pick(int salt, int ways) {
		int h = taste * 0x9E3779B1 + salt * 0x85EBCA77;
		h = (h ^ h >>> 15) * 0x2C1B3C6D;
		h = (h ^ h >>> 12) * 0x297A2D39;
		return Math.floorMod(h ^ h >>> 15, ways);
	}
}
