package io.github.gwmandrona.dfworlds.geo;

/** Terrain supplies this, and towns use it to place buildings on the ground. */
@FunctionalInterface
public interface SurfaceHeight {
	/** The y of the highest solid block in the column, before any buildings. */
	int at(int blockX, int blockZ);
}
