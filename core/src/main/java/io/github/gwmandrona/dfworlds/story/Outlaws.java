package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;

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
}
