package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.curse.Curses;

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
		/** Subject is a figure whom a vampire killed at night. */
		DRAINED,
		/** Subject is the false name of a vampire that a player saw through. */
		UNMASKED,
		/** Subject is the false name of a vampire who left. */
		FLED,
		/** Subject is a villain whose plot the player ended. */
		EXPOSED,
		/** Subject is an artifact. */
		RETURNED,
		/** Subject is an artifact that its maker gave to the player. */
		GIFTED,
		/** Subject is a site. */
		RECLAIMED,
		/** Subject is a site. */
		FOUNDED,
		/** Subject is a site. */
		BECAME_VILLAGE,
		/** Subject is a site. */
		BECAME_TOWN,
		/** The player became a necromancer. Subject is the slab or book, or -1. */
		LEARNED_SECRETS,
		/** The player dug down to the underworld. Subject is the demon waiting there, or -1. Site is the nearest one. */
		BREACHED,
		/** The same for a way that the player sealed, */
		SEALED,
		/** or broke open again. */
		UNSEALED,
		/** Subject is a figure who fell long ago, and whose bones the player brought to their family. */
		BROUGHT_HOME,
		/** The player bought their first house or land in a town. Subject is the site. */
		SETTLED,
		/** Subject is a tomb, vault or other place whose keeper the player put an end to. */
		CLEARED
	}

	public String tell(History history) {
		String site = history.siteName(siteId);
		return "In the year " + year + ", " + switch (kind) {
			case DIED -> history.figureName(subjectId) + " died" + (siteId >= 0 ? " in " + site : "");
			case SLEW -> player + " slew " + history.figureName(subjectId) + (siteId >= 0 ? " in " + site : "");
			case BROUGHT_HOME -> player + " brought the bones of " + history.figureName(subjectId) + " home to " + site;
			case DRAINED -> history.figureName(subjectId) + " was found drained of blood in " + site;
			case UNMASKED -> player + " saw through " + history.figureName(subjectId) + " in " + site + ", who was " + vampire(history);
			case FLED -> history.figureName(subjectId) + " vanished from " + site + ", and was " + vampire(history);
			case EXPOSED -> player + " ended the plot of " + history.figureName(subjectId) + " in " + site;
			case RETURNED -> player + " brought " + history.artifact(subjectId).map(history::artifactName)
					.filter(n -> !n.isEmpty()).orElse("a lost treasure") + " home to " + site;
			case GIFTED -> player + " was given " + history.artifact(subjectId).map(history::artifactName)
					.filter(n -> !n.isEmpty()).orElse("a treasure") + " in " + site;
			case RECLAIMED -> player + " reclaimed the ruins of " + history.siteName(subjectId);
			case FOUNDED -> player + " founded " + history.siteName(subjectId);
			case BECAME_VILLAGE -> history.siteName(subjectId) + " grew into a village under " + player;
			case BECAME_TOWN -> history.siteName(subjectId) + " grew into a town under " + player;
			case LEARNED_SECRETS -> player + " learned the secrets of life and death"
					+ history.artifact(subjectId).map(history::artifactName).filter(n -> !n.isEmpty()).map(n -> " from " + n).orElse("");
			case BREACHED -> player + " dug too deep near " + site + ", and opened the underworld";
			case SETTLED -> player + " bought a place of their own in " + site;
			case CLEARED -> player + " put an end to what kept watch below " + site;
			case SEALED -> player + " sealed the underworld near " + site;
			case UNSEALED -> player + " broke the seal on the underworld near " + site;
		} + ".";
	}

	private String vampire(History history) {
		return history.figure(subjectId).map(Curses::vampireBehind).map(id -> "the vampire " + history.figureName(id)).orElse("a vampire");
	}

	/** True if a figure is no longer among the living, or never was who they seemed to be. */
	public boolean endsLife() {
		return kind == Kind.SLEW || kind == Kind.DIED || kind == Kind.DRAINED || kind == Kind.UNMASKED || kind == Kind.FLED;
	}
}
