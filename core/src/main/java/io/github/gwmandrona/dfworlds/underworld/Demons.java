package io.github.gwmandrona.dfworlds.underworld;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.Comparator;
import java.util.Locale;
import java.util.Optional;

/** The demons that history has named. */
public final class Demons {
	private Demons() {
	}

	/** @param race a creature id from the export, such as DEMON_12 */
	public static boolean isDemon(String race) {
		return race.toUpperCase(Locale.ROOT).startsWith("DEMON");
	}

	/** One who got out long ago and settled above, and rules there if anyone does. */
	public static Optional<HistoricalFigure> escaped(History history) {
		return history.world().figures().stream().filter(figure -> figure.isAlive() && isDemon(figure.race()) && history.homeOf(figure).isPresent())
			.min(Comparator.comparingInt(HistoricalFigure::id));
	}

	/** What someone who knows the old stories says about the spires. */
	public static String tale(History history) {
		String words = "Far below the third cavern, spires of black glass stand in the magma, with a metal in them that is worth more than a town. "
			+ "Miners who took a little came home rich. Those who followed it to the root broke into the underworld, and did not come home at all.";
		HistoricalFigure demon = escaped(history).orElse(null);
		if (demon != null) {
			String home = history.homeOf(demon).map(Site::id).map(history::siteName).orElse("a dark place");
			words += " " + Names.sentences(history.figureName(demon.id()) + ", who sits in " + home + " now, came up out of such a hole.");
		}
		return words;
	}
}
