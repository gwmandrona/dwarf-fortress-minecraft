package io.github.gwmandrona.dfworlds.ship;

/**
 * Where a harbor lies. Its own coordinates begin in the middle of the edge of the quay: x runs along the shore and z out
 * to sea, so that everything can be drawn as if the sea were in the south.
 *
 * @param site    the town it belongs to
 * @param large   with a crane, a lighthouse, a warehouse and room for the largest ships
 * @param quarter quarter turns clockwise, as Minecraft turns buildings
 * @param fairway where the sea is deep enough by itself. A channel is dug to there.
 */
public record Harbor(int site, boolean large, int x, int z, int quarter, int fairway) {
	/** Of the quay. The highest water is one block lower. */
	public static final int LEVEL = 63;
	/** The bottom of the basin. */
	public static final int BOTTOM = 57;
	/** Where the ground is no higher than this, every ship can sail. */
	public static final int DEEP = 58;
	/** From the middle of the channel to its sides. */
	public static final int CHANNEL = 10;
	/** The quay goes this far out. */
	public static final int EDGE = 3;

	/** Blocks from the middle to the sides of the quay. */
	public int half() { return large ? 21 : 9; }

	/** Blocks from the edge of the land to the back of the quay. */
	public int back() { return large ? 17 : 11; }

	/** Blocks from the middle to the sides of the basin. */
	public int basinHalf() { return large ? 31 : 16; }

	public int basinEnd() { return large ? 80 : 62; }

	/** Where the pier in the middle ends. */
	public int pierEnd() { return large ? 36 : 22; }

	public int worldX(int dx, int dz) {
		return x + switch (quarter) {
			case 1 -> -dz;
			case 2 -> -dx;
			case 3 -> dz;
			default -> dx;
		};
	}

	public int worldZ(int dx, int dz) {
		return z + switch (quarter) {
			case 1 -> dx;
			case 2 -> -dz;
			case 3 -> -dx;
			default -> dz;
		};
	}

	/** The harbor's own coordinates of a place in the world. */
	public int[] local(int worldX, int worldZ) {
		int dx = worldX - x, dz = worldZ - z;
		return switch (quarter) {
			case 1 -> new int[] {dz, -dx};
			case 2 -> new int[] {-dx, -dz};
			case 3 -> new int[] {-dz, dx};
			default -> new int[] {dx, dz};
		};
	}

	/** Which way ships look that lie with their bow to the sea, in Minecraft's degrees. */
	public float yaw() { return quarter * 90; }

	public boolean isQuay(int dx, int dz) { return Math.abs(dx) <= half() && dz >= -back() && dz <= EDGE; }

	public boolean isBasin(int dx, int dz) { return Math.abs(dx) <= basinHalf() && dz > EDGE && dz <= basinEnd(); }

	public boolean isChannel(int dx, int dz) { return Math.abs(dx) <= CHANNEL && dz > basinEnd() && dz <= fairway; }

	/** True if any part of it may be this close. */
	public boolean touches(int minX, int minZ, int maxX, int maxZ) {
		int side = basinHalf() + 1, back = back() + 1, front = Math.max(fairway, basinEnd()) + 1;
		int x1 = worldX(-side, -back), z1 = worldZ(-side, -back), x2 = worldX(side, front), z2 = worldZ(side, front);
		return maxX >= Math.min(x1, x2) && minX <= Math.max(x1, x2) && maxZ >= Math.min(z1, z2) && minZ <= Math.max(z1, z2);
	}

	/**
	 * A place where a ship lies with her side at a pier and her bow to the sea.
	 *
	 * @param side -1 or 1
	 * @return x and z of the middle of the ship, in the harbor's own coordinates
	 */
	public double[] berth(ShipKind kind, int side) {
		double out = kind.half + 0.75;
		// Cutters lie at the inner pier, as far as it goes.
		if (!large) return new double[] {-(1.5 + out) + 0.5, 6 + kind.length / 2.0};
		return new double[] {side * (17.5 + out) + 0.5, 6 + kind.length / 2.0};
	}

	/** Where merchants lie, across the end of the pier in the middle. */
	public double[] roads(ShipKind kind) { return new double[] {0.5, pierEnd() + 1 + kind.half + 0.75}; }

	/** Open water before the harbor. */
	public int[] offing() { return new int[] {0, Math.max(fairway, basinEnd()) + 14}; }
}
