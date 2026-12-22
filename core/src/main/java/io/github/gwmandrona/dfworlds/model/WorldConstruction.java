package io.github.gwmandrona.dfworlds.model;

import java.util.List;

/** A road, bridge, tunnel or wall that crosses world tiles. */
public record WorldConstruction(int id, String name, String type, List<Coord> tiles) {
}
