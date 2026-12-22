package io.github.gwmandrona.dfworlds.model;

import java.util.List;

/**
 * A town, fortress, cave, tomb or other place.
 *
 * @param type     as exported, such as "town", "dark fortress", "forest retreat" or "cave"
 * @param coord    the world tile it is on
 * @param bounds   its extent in sixteenths of a world tile, or null if the export has none
 * @param civId    the civilization that founded it, or -1
 * @param ownerId  the entity that holds it now, or -1. A built site with no owner is a ruin.
 */
public record Site(int id, String type, String name, Coord coord, Bounds bounds, int civId, int ownerId,
		List<Structure> structures, Fields fields) {
	/** Inclusive corners, counted in sixteenths of a world tile from the north-west corner of the map. */
	public record Bounds(int minX, int minY, int maxX, int maxY) {
	}
}
