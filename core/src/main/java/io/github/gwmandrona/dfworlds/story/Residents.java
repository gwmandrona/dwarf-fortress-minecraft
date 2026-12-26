package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.faith.Creed;
import io.github.gwmandrona.dfworlds.model.*;
import java.util.*;

/** Living, named people of each settlement, most important first. */
public final class Residents {
	private final Map<Integer, List<HistoricalFigure>> bySite = new HashMap<>();
	private final Set<Integer> leaders = new HashSet<>();
	private final Set<Integer> officials = new HashSet<>();

	public Residents(History history) {
		for (Entity group : history.world().entities()) {
			group.assignments().forEach(a -> leaders.add(a.figureId()));
			// A faith that rose since the export has a prophet, whom nobody has to obey.
			if (!group.fields().has(Creed.TENET)) group.assignments().forEach(a -> officials.add(a.figureId()));
		}
		for (HistoricalFigure figure : history.world().figures()) {
			if (!figure.isAlive() || figure.deity() || figure.force() || Beasts.isBeast(figure)) continue;
			history.homeOf(figure).filter(s -> SiteFate.of(history, s).kind() == SiteFate.Kind.STANDING)
					.ifPresent(s -> bySite.computeIfAbsent(s.id(), k -> new ArrayList<>()).add(figure));
		}
		Comparator<HistoricalFigure> order = Comparator.comparing((HistoricalFigure f) -> !leaders.contains(f.id()))
				.thenComparing(Comparator.comparingInt((HistoricalFigure f) -> history.killsBy(f.id()).size()).reversed())
				.thenComparingInt(HistoricalFigure::id);
		bySite.values().forEach(list -> list.sort(order));
	}

	public List<HistoricalFigure> of(int siteId) { return Collections.unmodifiableList(bySite.getOrDefault(siteId, List.of())); }
	/** True if they can give orders, unlike some who lead others. */
	public boolean isOfficial(HistoricalFigure figure) { return officials.contains(figure.id()); }
	public boolean isLeader(HistoricalFigure figure) { return leaders.contains(figure.id()); }
}
