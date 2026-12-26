package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.faith.Tenet;

/**
 * Something that a player does for a faith, or against one.
 *
 * @param creed the faith it is about, or for {@link Kind#FOUND} the god
 * @param site  the town where they do it
 * @param by    how many percent of the town listen to them
 * @param tenet for {@link Kind#FOUND}, or null
 */
public record Calling(Kind kind, int creed, int site, int by, Tenet tenet) {
	public enum Kind {
		TAKE, LEAVE,
		/** People take the faith up, or leave it if {@code by} is negative. */
		PREACH,
		FOUND,
		/** A ruler promises to leave those who believe something else in peace. */
		SPARE,
		/** Everybody hears of the cult in this town. */
		EXPOSE
	}

	public static Calling take(int creed) { return new Calling(Kind.TAKE, creed, -1, 0, null); }
	public static Calling leave() { return new Calling(Kind.LEAVE, -1, -1, 0, null); }
	public static Calling preach(int creed, int site, int by) { return new Calling(Kind.PREACH, creed, site, by, null); }
	public static Calling found(int god, int site, Tenet tenet) { return new Calling(Kind.FOUND, god, site, 0, tenet); }
	public static Calling spare(int site) { return new Calling(Kind.SPARE, -1, site, 0, null); }
	public static Calling expose(int site) { return new Calling(Kind.EXPOSE, -1, site, 0, null); }
}
