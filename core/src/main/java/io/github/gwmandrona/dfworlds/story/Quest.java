package io.github.gwmandrona.dfworlds.story;

/**
 * A task that finishes something history left open.
 *
 * @param targetId figure to defeat, artifact to recover or site to clear, depending on the kind
 * @param targetSiteId where to look, or -1 if nobody knows
 * @param giverId a living figure at the giver's site
 */
public record Quest(Kind kind, int targetId, int targetSiteId, int giverId, int giverSiteId,
					int renown, String title, String plea) {
	public enum Kind { SLAY_BEAST, SETTLE_GRUDGE, RECOVER_ARTIFACT, CLEAR_DUNGEON }

	/** Stable across restarts and re-exports of the same world, so progress can be saved against it. */
	public String key() {
		return kind.name().toLowerCase(java.util.Locale.ROOT) + "/" + targetId;
	}

	/** The deed that finishes it. */
	public Deed.Kind needs() {
		return switch (kind) {
			case RECOVER_ARTIFACT -> Deed.Kind.RETURNED;
			case CLEAR_DUNGEON -> Deed.Kind.CLEARED;
			default -> Deed.Kind.SLEW;
		};
	}

	/** What finishing this quest writes into history. */
	public Deed deed(int year, String player) {
		return new Deed(needs(), targetId, kind == Kind.RECOVER_ARTIFACT ? giverSiteId : targetSiteId, year, player);
	}
}
