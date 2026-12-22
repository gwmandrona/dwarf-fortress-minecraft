package io.github.gwmandrona.dfworlds.model;

import java.util.List;

/** A named surface region, such as a forest or a mountain range. */
public record Region(int id, String name, String type, String evilness, List<Coord> tiles) {
}
