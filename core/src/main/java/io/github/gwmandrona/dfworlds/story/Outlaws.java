package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;

/** Bandits, who live in camps and take what they want. */
public final class Outlaws {
	private Outlaws() {}

	public static boolean isCamp(Site site) {
		return site.type().equalsIgnoreCase("camp");
	}

	public static boolean isBandit(History history, HistoricalFigure figure) {
		return !Beasts.isBeast(figure) && history.homeOf(figure).filter(Outlaws::isCamp).isPresent();
	}
}
