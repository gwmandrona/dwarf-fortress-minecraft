package io.github.gwmandrona.dfworlds.building;

/**
 * One block-shaped part of a house, walls included. A house is made of one or more of them, which share their inside.
 *
 * @param jut blocks that the upper floors reach out over the street in the south
 */
record Mass(int x0, int z0, int x1, int z1, int storeys, Roof roof, int jut) {
	enum Roof {
		/** Two slopes, with the ridge from west to east. */
		ALONG_X,
		/** The same from north to south. */
		ALONG_Z,
		/** Slopes on all sides. */
		HIP, FLAT, NONE }

	Mass(int x0, int z0, int x1, int z1, int storeys, Roof roof) { this(x0, z0, x1, z1, storeys, roof, 0); }

	int south(int storey) { return storey > 0 ? z1 + jut : z1; }

	boolean covers(int storey, int x, int z) { return storey < storeys && x >= x0 && x <= x1 && z >= z0 && z <= south(storey); }

	/** Where the roof begins. */
	int top() { return storeys * Frame.STOREY; }

	/** The height of the roof over this column, or -1 if it does not reach that far. It hangs over on all sides. */
	int roofAt(int x, int z, int eaves) {
		int south = south(storeys - 1);
		if (roof == Roof.NONE || x < x0 - eaves || x > x1 + eaves || z < z0 - eaves || z > south + eaves) return -1;
		int inX = Math.min(x - x0, x1 - x) + eaves, inZ = Math.min(z - z0, south - z) + eaves;
		return top() + 1 - eaves + switch (roof) {
			case ALONG_X -> inZ;
			case ALONG_Z -> inX;
			case HIP -> Math.min(inX, inZ);
			default -> eaves;
		};
	}
}
