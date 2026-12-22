package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.*;
import java.util.*;

/** Tells monsters of legend from people. */
public final class Beasts {
	private static final Set<String> RACES = Set.of("dragon", "hydra", "bronze colossus", "roc", "cyclops", "ettin",
			"giant", "minotaur", "forgotten beast", "titan", "demon", "night creature", "werebeast");

	private Beasts() {}

	public static boolean isBeast(HistoricalFigure figure) {
		String race = Names.race(figure.race());
		return RACES.contains(race) || race.startsWith("night creature") || race.startsWith("were");
	}
}
