package io.github.gwmandrona.dfworlds.story;

/**
 * A task that finishes something history left open.
 *
 * @param targetId figure to defeat or artifact to recover, depending on the kind
 * @param targetSiteId where to look, or -1 if nobody knows
 * @param giverId a living figure at the giver's site
 */
public record Quest(Kind kind, int targetId, int targetSiteId, int giverId, int giverSiteId,
					int renown, String title, String plea) {
	public enum Kind { SLAY_BEAST, SETTLE_GRUDGE, RECOVER_ARTIFACT }

	/** Stable across restarts and re-exports of the same world, so progress can be saved against it. */
	public String key() {
		return kind.name().toLowerCase(java.util.Locale.ROOT) + "/" + targetId;
	}

	/** What finishing this quest writes into history. */
	public Deed deed(int year, String player) {
		return kind == Kind.RECOVER_ARTIFACT
				? new Deed(Deed.Kind.RETURNED, targetId, giverSiteId, year, player)
				: new Deed(Deed.Kind.SLEW, targetId, targetSiteId, year, player);
	}
}
