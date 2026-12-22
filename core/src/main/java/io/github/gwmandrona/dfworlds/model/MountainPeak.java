package io.github.gwmandrona.dfworlds.model;

/** A named peak. */
public record MountainPeak(int id, String name, Coord coord, int height, boolean volcano) {
}
