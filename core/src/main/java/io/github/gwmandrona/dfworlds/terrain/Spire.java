package io.github.gwmandrona.dfworlds.terrain;

/**
 * A column of obsidian with a little deep metal in it, from the floor of the magma sea up to below the third cavern. Its
 * position is worked out from the export alone, so land that was made long ago has them in the same places.
 */
public final class Spire {
	/** There is at most one in each square of this size. */
	public static final int CELL = 176;
	/** No block of any spire is higher than this. */
	public static final int TOP = -165;
	private static final double RADIUS_SQUARED = 9;
	/** How far down the shaft that history calls the way to the underworld can be opened: just below the lava's surface. */
	public static final int ROOT = -207;

	private final int cellX;
	private final int cellZ;
	private final double offsetX;
	private final double offsetZ;

	Spire(int cellX, int cellZ, double offsetX, double offsetZ) {
		this.cellX = cellX;
		this.cellZ = cellZ;
		this.offsetX = offsetX;
		this.offsetZ = offsetZ;
	}

	double distanceSquared(int x, int z) {
		double dx = x - cellX * CELL - offsetX;
		double dz = z - cellZ * CELL - offsetZ;
		return dx * dx + dz * dz;
	}

	/** True for columns that are part of it. */
	public boolean contains(int x, int z) {
		return distanceSquared(x, z) <= RADIUS_SQUARED;
	}

	/** The block column nearest to its middle. The three by three columns around that are all part of it. */
	public int x() {
		return (int) Math.round(cellX * CELL + offsetX);
	}

	public int z() {
		return (int) Math.round(cellZ * CELL + offsetZ);
	}

	/** True for the nine columns that open when the underworld does. */
	public boolean isCore(int x, int z) {
		return Math.abs(x - x()) <= 1 && Math.abs(z - z()) <= 1;
	}
}
