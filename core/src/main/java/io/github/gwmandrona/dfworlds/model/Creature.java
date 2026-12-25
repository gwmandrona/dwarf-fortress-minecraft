package io.github.gwmandrona.dfworlds.model;

import java.util.Set;

/**
 * A kind of creature. The id is upper case, such as DWARF; flags are lower case, such as large_roaming.
 *
 * @param description what one looks like, in Dwarf Fortress's words. Empty unless the player ran the mod's script for it.
 */
public record Creature(String id, String singular, String plural, Set<String> flags, String description) {
	public Creature(String id, String singular, String plural, Set<String> flags) {
		this(id, singular, plural, flags, "");
	}
}
