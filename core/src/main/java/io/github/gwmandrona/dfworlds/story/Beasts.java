package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.night.Experiment;
import java.util.*;

/** Tells monsters of legend from people. */
public final class Beasts {
	private static final Set<String> RACES = Set.of("dragon", "hydra", "bronze colossus", "roc", "cyclops", "ettin",
			"giant", "minotaur", "forgotten beast", "titan", "demon", "night creature", "night troll", "werebeast");

	/** On a figure who is an animal: it cannot speak and belongs to no people. */
	public static final String WILD = "wild_animal";

	private Beasts() {}

	public static boolean isBeast(HistoricalFigure figure) {
		if (figure.fields().has(WILD)) return true;
		if (Experiment.isMonster(figure.race())) return true;
		String race = Names.race(figure.race());
		return RACES.contains(race) || race.startsWith("night creature") || race.startsWith("were");
	}

	/**
	 * One of the immortals who have watched over a "mysterious" lair, dungeon or palace since before history began. They never
	 * leave it, and kill whoever comes.
	 */
	public static boolean isGuardian(HistoricalFigure figure) { return guardianRank(figure) > 0; }

	/** From 1 for the guardian of a lair to 3 for that of a palace, or 0 for anyone else. The export has it as "MYTHICAL_1_3". */
	public static int guardianRank(HistoricalFigure figure) {
		return figure.fields().all(Curses.INTERACTION).stream().filter(i -> i.startsWith("MYTHICAL"))
			.mapToInt(i -> Math.clamp(Fields.parseInt(i.substring(i.lastIndexOf('_') + 1)), 1, 3)).max().orElse(0);
	}
}
