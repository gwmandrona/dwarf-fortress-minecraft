package io.github.gwmandrona.dfworlds.smithing;

import java.util.List;

/**
 * What becomes of a hard metal with one or two soft ones in it.
 *
 * @param name     such as "Duskwrought steel"
 * @param color    red, green and blue
 * @param wear     how long things made of it last, compared to the plain metal
 * @param distance how far apart the two additions stand in the ring of this world, or 0 if it is only one
 */
public record Alloy(Metal base, Addition first, Addition second, String name, int color, List<Grant> traits, double wear, int distance) {
	/** Two metals that belong together. */
	public boolean isTrue() {
		return distance == 1;
	}

	/** Two metals that drove each other out, so that only the plain metal is left. */
	public boolean isSpoiled() {
		return traits.isEmpty();
	}
}
