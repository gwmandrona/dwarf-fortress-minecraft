package io.github.gwmandrona.dfworlds.living;

import java.util.Set;

/**
 * What the simulation must leave alone, because a player is there, built it or has promised something about it.
 * Shielded figures do not die, not even of old age.
 */
public record Shield(Set<Integer> sites, Set<Integer> figures, Set<Integer> artifacts) {
	public static final Shield NONE = new Shield(Set.of(), Set.of(), Set.of());

	public Shield {
		sites = Set.copyOf(sites);
		figures = Set.copyOf(figures);
		artifacts = Set.copyOf(artifacts);
	}
}
