package io.github.gwmandrona.dfworlds.doom;

/**
 * Something that a player does against a {@link Doom}.
 *
 * @param target a foothold, a civilization or a town, or -1
 */
public record Defiance(Kind kind, int target) {
	public enum Kind {
		/** A foothold is destroyed. */
		RAZE,
		/** A people swears to fight. */
		PACT,
		/** A town is prepared. */
		READY,
		/** A herald and its pack were beaten before a town. */
		REPEL,
		/** The allies set out. */
		MARCH,
		SLAY, BIND, APPEASE
	}

	public static Defiance of(Kind kind) { return new Defiance(kind, -1); }
}
