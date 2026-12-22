package io.github.gwmandrona.dfworlds.model;

import java.util.List;

/** A river from its source to its end. {@code end} is the tile it flows into, which can be off the map. */
public record River(String name, List<Point> path, Coord end) {
	/** One tile of the course. {@code exitTile} is where, from 0 to 15, the river leaves the tile's edge. */
	public record Point(int x, int y, int flow, int exitTile, int elevation) {
	}
}
