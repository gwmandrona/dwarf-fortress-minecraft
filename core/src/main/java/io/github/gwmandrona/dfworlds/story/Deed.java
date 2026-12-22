package io.github.gwmandrona.dfworlds.story;

/**
 * Something a player did that changed the world. Deeds continue the exported history,
 * so they are kept as facts (ids) and only turned into sentences when shown.
 */
public record Deed(Kind kind, int subjectId, int siteId, int year, String player) {
	public enum Kind {
		/** Subject is a figure. */
		SLEW,
		/** Subject is an artifact. */
		RETURNED,
		/** Subject is a site. */
		RECLAIMED
	}

	public String tell(History history) {
		String site = history.siteName(siteId);
		return "In the year " + year + ", " + player + switch (kind) {
			case SLEW -> " slew " + history.figureName(subjectId) + (siteId >= 0 ? " in " + site : "");
			case RETURNED -> " brought " + history.artifact(subjectId).map(a -> Names.within(a.name()))
					.filter(n -> !n.isEmpty()).orElse("a lost treasure") + " home to " + site;
			case RECLAIMED -> " reclaimed the ruins of " + history.siteName(subjectId);
		} + ".";
	}
}
