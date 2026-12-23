package io.github.gwmandrona.dfworlds.story;

/**
 * Something a player did that changed the world. Deeds continue the exported history,
 * so they are kept as facts (ids) and only turned into sentences when shown.
 */
public record Deed(Kind kind, int subjectId, int siteId, int year, String player) {
	public enum Kind {
		/** Subject is a figure. */
		SLEW,
		/** Subject is a figure who died without a player's help. */
		DIED,
		/** Subject is an artifact. */
		RETURNED,
		/** Subject is an artifact that its maker gave to the player. */
		GIFTED,
		/** Subject is a site. */
		RECLAIMED,
		/** Subject is a site. */
		BECAME_VILLAGE,
		/** Subject is a site. */
		BECAME_TOWN,
		/** The player became a necromancer. Subject is the slab or book, or -1. */
		LEARNED_SECRETS
	}

	public String tell(History history) {
		String site = history.siteName(siteId);
		return "In the year " + year + ", " + switch (kind) {
			case DIED -> history.figureName(subjectId) + " died" + (siteId >= 0 ? " in " + site : "");
			case SLEW -> player + " slew " + history.figureName(subjectId) + (siteId >= 0 ? " in " + site : "");
			case RETURNED -> player + " brought " + history.artifact(subjectId).map(a -> Names.within(a.name()))
					.filter(n -> !n.isEmpty()).orElse("a lost treasure") + " home to " + site;
			case GIFTED -> player + " was given " + history.artifact(subjectId).map(a -> Names.within(a.name()))
					.filter(n -> !n.isEmpty()).orElse("a treasure") + " in " + site;
			case RECLAIMED -> player + " reclaimed the ruins of " + history.siteName(subjectId);
			case BECAME_VILLAGE -> history.siteName(subjectId) + " grew into a village under " + player;
			case BECAME_TOWN -> history.siteName(subjectId) + " grew into a town under " + player;
			case LEARNED_SECRETS -> player + " learned the secrets of life and death"
					+ history.artifact(subjectId).map(a -> Names.within(a.name())).filter(n -> !n.isEmpty()).map(n -> " from " + n).orElse("");
		} + ".";
	}
}
