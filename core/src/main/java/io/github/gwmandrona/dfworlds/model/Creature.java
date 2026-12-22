package io.github.gwmandrona.dfworlds.model;

import java.util.Set;

/** A kind of creature. The id is upper case, such as DWARF; flags are lower case, such as large_roaming. */
public record Creature(String id, String singular, String plural, Set<String> flags) {
}
