package io.github.gwmandrona.dfworlds.fortress;

/** A block position, for code that knows nothing of Minecraft. */
public record Spot(int x, int y, int z) {
	public Spot towards(Side side) {
		return plus(side.dx, side.dy, side.dz);
	}

	Spot plus(int dx, int dy, int dz) {
		return new Spot(x + dx, y + dy, z + dz);
	}
}
