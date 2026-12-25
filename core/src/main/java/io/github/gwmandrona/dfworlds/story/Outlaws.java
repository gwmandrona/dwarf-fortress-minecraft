package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import java.util.Comparator;
import java.util.Optional;

/** Bandits, who live in camps and take what they want. */
public final class Outlaws {
	/** The type of a camp whose people fled a destroyed town. They mean no harm. */
	public static final String REFUGE = "refugee camp";

	private Outlaws() {}

	public static boolean isCamp(Site site) {
		return site.type().equalsIgnoreCase("camp");
	}

	public static boolean isRefuge(Site site) {
		return site.type().equalsIgnoreCase(REFUGE);
	}

	/** Also true for the guardians of mysterious places, who are no friendlier. */
	public static boolean isBandit(History history, HistoricalFigure figure) {
		return !Beasts.isBeast(figure) && (Beasts.isGuardian(figure) || history.homeOf(figure).filter(Outlaws::isCamp).isPresent());
	}

	/** Whom the gang of a camp follows: the one with the most blood on their hands. */
	public static Optional<HistoricalFigure> chiefOf(History history, Site camp) {
		return !isCamp(camp) ? Optional.empty() : history.livingAt(camp.id()).stream().filter(f -> !Beasts.isBeast(f) && !Names.within(f.name()).isEmpty())
			.min(Comparator.comparingInt((HistoricalFigure f) -> -history.killsBy(f.id()).size()).thenComparingInt(HistoricalFigure::id));
	}
}
