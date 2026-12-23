package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.History;
import java.util.Locale;

/** Which needs a person has. */
public final class Needs {
	public static final int GROWN_UP = 12;

	private Needs() {}

	/** @param familyHere true if someone of their family lives in the same town */
	public static boolean has(History history, HistoricalFigure person, Need need, boolean familyHere) {
		boolean child = isChild(person, history.world().currentYear());
		return switch (need) {
			case COMPANY -> true;
			case FAMILY -> familyHere;
			// Every dwarf drinks, and most others do.
			case DRINK -> !child && (person.race().toUpperCase(Locale.ROOT).equals("DWARF") || person.id() % 3 != 0);
			case PRAYER -> !child && (history.gods().of(person).isPresent() || person.id() % 2 == 0);
			case WORK -> !child && !Goods.tradeOf(person).isEmpty();
		};
	}

	/** As old as Dwarf Fortress's dwarves are when they start to work. */
	public static boolean isChild(HistoricalFigure person, int year) {
		return person.birthYear() >= 0 && year - person.birthYear() < GROWN_UP;
	}
}
