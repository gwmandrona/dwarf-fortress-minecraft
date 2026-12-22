package io.github.gwmandrona.dfworlds.model;

import java.util.List;

/** A cavern layer, magma sea or underworld region. Depth 1 is the layer nearest the surface. */
public record UndergroundRegion(int id, String type, int depth, List<Coord> tiles) {
}
