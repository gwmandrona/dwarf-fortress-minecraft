package io.github.gwmandrona.dfworlds.model;

/** A named continent or island, by its bounding box. */
public record Landmass(int id, String name, Coord min, Coord max) {
}
