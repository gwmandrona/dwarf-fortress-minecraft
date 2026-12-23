package io.github.gwmandrona.dfworlds.living;

import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.util.Comparator;
import java.util.List;

/** Picks what people talk about from everything that has happened lately. */
public final class News {
	private static final int YEARS = 3;

	private News() {
	}

	/** Recent events that people in this town would tell a stranger, the best first. */
	public static List<HistoricalEvent> heardIn(History history, List<HistoricalEvent> since, Site town) {
		Teller teller = new Teller(history);
		int now = history.world().currentYear();
		return since.reversed().stream().takeWhile(e -> e.year() >= now - YEARS)
			.filter(e -> interest(history, e) - distance(history, e, town) > 0 && teller.tell(e).isPresent())
			.sorted(Comparator.comparingInt((HistoricalEvent e) -> distance(history, e, town) + (now - e.year()) * 3 - interest(history, e))).toList();
	}

	/** True if it is worth telling a player who is not even there. */
	public static boolean isBig(History history, HistoricalEvent event) {
		return interest(history, event) >= 7;
	}

	private static int interest(History history, HistoricalEvent event) {
		int weight = Teller.weight(event);
		if (!event.isType(Events.DIED)) return weight;
		HistoricalFigure victim = history.world().figure(History.id(event, "hfid"));
		return victim != null && Beasts.isBeast(victim) ? 9 : weight;
	}

	/** Word gets weaker with every two world tiles. */
	private static int distance(History history, HistoricalEvent event, Site town) {
		return history.site(History.id(event, History.SITE)).map(s -> Ambitions.distance(s, town) / 2).orElse(0);
	}
}
