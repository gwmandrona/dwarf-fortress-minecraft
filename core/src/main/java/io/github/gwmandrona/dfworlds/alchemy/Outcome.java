package io.github.gwmandrona.dfworlds.alchemy;

import java.util.List;

/**
 * What becomes of a mixture.
 *
 * @param first    the strongest essence, or -1 if nothing is left
 * @param second   the next one, or -1 if there is none, or if two are equally strong
 * @param strength from 1 to 3
 * @param quenched the lower essence of each pair that destroyed each other
 */
public record Outcome(Kind kind, int first, int second, int strength, List<Integer> quenched) {
	public enum Kind {
		/** Something that works. */
		BREW,
		/** Too little of anything. Only gray water. */
		INERT,
		/** Two essences are equally strong, and fight over it until it blows up. */
		UNSETTLED
	}
}
