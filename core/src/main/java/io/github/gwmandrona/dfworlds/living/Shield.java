package io.github.gwmandrona.dfworlds.living;

import java.util.Set;

/**
 * What the simulation must leave alone, because a player is there, built it or has promised something about it.
 * Shielded figures do not die, not even of old age. They take over no work or office either, unless they live in a watched town.
 *
 * @param watched   towns where a player is now. Nothing is decided there by chance either, but a {@link Raid} may come.
 * @param campaigns armies that players see or march with. The game tells how it goes with them, however long it takes.
 */
public record Shield(Set<Integer> sites, Set<Integer> figures, Set<Integer> artifacts, Set<Integer> watched, Set<Integer> campaigns) {
	public static final Shield NONE = new Shield(Set.of(), Set.of(), Set.of());

	public Shield(Set<Integer> sites, Set<Integer> figures, Set<Integer> artifacts) {
		this(sites, figures, artifacts, Set.of());
	}

	public Shield(Set<Integer> sites, Set<Integer> figures, Set<Integer> artifacts, Set<Integer> watched) {
		this(sites, figures, artifacts, watched, Set.of());
	}

	public Shield {
		sites = Set.copyOf(sites);
		figures = Set.copyOf(figures);
		artifacts = Set.copyOf(artifacts);
		watched = Set.copyOf(watched);
		campaigns = Set.copyOf(campaigns);
	}
}
