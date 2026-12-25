package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Beasts;
import java.util.Locale;

/** How long people live. The ranges are Dwarf Fortress's own. */
public final class Ages {
	public static final int ADULT = 18;
	private static final int NEVER = Integer.MAX_VALUE;
	/** The part of the shortest natural life after which people hand on their work, and have no more children. */
	private static final double LATE = 0.75;

	private Ages() {
	}

	/**
	 * The year a figure dies of old age if nothing else happens first. Always the same for the same figure.
	 *
	 * @param exported people already past their time then are given a few more years, so they do not all die at once
	 */
	static int lastYear(HistoricalFigure figure, int exported) {
		int[] range = span(figure);
		if (range == null || Beasts.isBeast(figure) || isUndying(figure)) return NEVER;
		int luck = Math.floorMod(figure.id() * 0x9E3779B9 >>> 7, 1000);
		int year = figure.birthYear() + range[0] + luck % (range[1] - range[0] + 1);
		return year > exported ? year : exported + luck % 15;
	}

	/** The youngest and the oldest age at which this people dies, or null if it does not. */
	private static int[] span(HistoricalFigure figure) {
		return switch (figure.race().toUpperCase(Locale.ROOT)) {
			case "DWARF" -> new int[] {150, 170};
			case "HUMAN", "KOBOLD" -> new int[] {60, 120};
			case "ELF", "GOBLIN" -> null;
			default -> new int[] {60, 100};
		};
	}

	public static boolean isGrown(HistoricalFigure figure, int year) { return figure.birthYear() + ADULT <= year; }

	/** True once someone has their best years behind them, which never happens to elves and goblins. */
	static boolean isOld(HistoricalFigure figure, int year) {
		int[] range = span(figure);
		return range != null && !isUndying(figure) && year - figure.birthYear() >= range[0] * LATE;
	}

	/** Necromancers, vampires and werebeasts do not age. Neither does a mask, which only its vampire can take off. */
	private static boolean isUndying(HistoricalFigure figure) {
		return !figure.fields().all("interaction_knowledge").isEmpty() || figure.fields().has(Curses.INTERACTION) || Curses.isMask(figure);
	}
}
