package io.github.gwmandrona.dfworlds.faith;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;

/**
 * A faith. Organized ones are groups of the world, such as the holy orders of an export and everything that prophets found. People
 * who pray to a god without belonging to any of those keep the old faith of that god.
 *
 * @param id      the group, or {@link #old} for an old faith. Never -1.
 * @param god     whom it worships, who does not have to be a god
 * @param founder who founded it since the export, or -1
 * @param hero    the player who founded it, or an empty string
 * @param civ     the people it began among, or -1
 * @param seat    its holy town, or -1
 * @param secret  true for a cult that nobody has found out
 */
public record Creed(int id, int god, Tenet tenet, int founder, String hero, int civ, int seat, boolean secret) {
	/** On a site: what its people believe, as {@link Following#write} puts it. */
	public static final String BELIEFS = "beliefs";
	/** On a figure: the faith they took up since the export. */
	public static final String TAKEN = "faith_taken";

	/** On a group that is a faith founded since the export: its {@link Tenet}. */
	public static final String TENET = "tenet";

	/** The old faith of a god. */
	public static int old(int god) { return -2 - god; }
	/** Whose old faith it is, or -1 if it is an organized one. */
	public static int godOf(int creed) { return creed <= -2 ? -2 - creed : -1; }

	public boolean isOld() { return id <= -2; }

	public Creed seatedIn(int site) { return new Creed(id, god, tenet, founder, hero, civ, site, secret); }
	public Creed revealed() { return new Creed(id, god, tenet, founder, hero, civ, seat, false); }

	/** For the middle of a sentence: "the Order of Ash", or "the old faith of Dakas". */
	public static String name(History history, int creed) {
		if (creed == -1) return "no god at all";
		return creed >= 0 ? history.entityName(creed) : "the old faith of " + history.figureName(godOf(creed));
	}

	/** The one worshipped, such as "the dragon Smolder". Gods go without. */
	public static String whom(History history, int god) {
		HistoricalFigure figure = history.world().figure(god);
		return figure == null ? "someone forgotten" : (figure.deity() || figure.force() ? "" : "the " + Names.race(figure) + " ") + history.figureName(god);
	}
}
