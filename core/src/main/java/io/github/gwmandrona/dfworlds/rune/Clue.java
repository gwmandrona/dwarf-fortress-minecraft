package io.github.gwmandrona.dfworlds.rune;

import java.util.HashSet;
import java.util.List;

/**
 * Runes of which a player knows more than how they look.
 *
 * @param title where they were found
 * @param signs in the order in which they stand
 * @param named what the plain words beside them speak of, in no order. Some of it may be missing.
 * @param words what else was written there
 */
public record Clue(String title, List<Integer> signs, List<Sense> named, String words) {
	public Clue {
		signs = List.copyOf(signs);
		named = List.copyOf(named);
	}

	/** True if the plain words leave nothing out. */
	public boolean isWhole() { return new HashSet<>(named).size() == new HashSet<>(signs).size(); }

	/** Such as "It speaks of fire and blood. The rest is worn away." */
	public String plain() {
		if (named.isEmpty()) return "Nobody wrote down what it says.";
		List<String> parts = named.stream().map(Sense::word).toList();
		String all = parts.size() == 1 ? parts.getFirst() : String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.getLast();
		return "It speaks of " + all + "." + (isWhole() ? "" : " The rest is worn away.");
	}
}
