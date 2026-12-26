package io.github.gwmandrona.dfworlds.fortress;

/** The six ways out of a block, in Minecraft's order. */
public enum Side {
	DOWN(0, -1, 0), UP(0, 1, 0), NORTH(0, 0, -1), SOUTH(0, 0, 1), WEST(-1, 0, 0), EAST(1, 0, 0);

	final int dx;
	final int dy;
	final int dz;

	Side(int dx, int dy, int dz) {
		this.dx = dx;
		this.dy = dy;
		this.dz = dz;
	}

	public int dx() { return dx; }

	public int dy() { return dy; }

	public int dz() { return dz; }

	public Side opposite() {
		return values()[ordinal() ^ 1];
	}

	/** The one of the four walls that is nearest to someone who stands this far east and south of the middle. */
	public static Side towards(double east, double south) {
		return Math.abs(east) > Math.abs(south) ? east > 0 ? EAST : WEST : south > 0 ? SOUTH : NORTH;
	}
}
