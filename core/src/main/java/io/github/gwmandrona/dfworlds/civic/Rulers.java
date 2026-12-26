package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Residents;
import java.util.List;
import java.util.Optional;

/** Who has a say in a town. */
public final class Rulers {
	private static final int GROWN_UP = 18;

	private Rulers() {
	}

	/** Those who hold an office, among the people who are there. */
	public static List<HistoricalFigure> among(List<HistoricalFigure> people, Residents residents, int year) {
		return people.stream().filter(residents::isOfficial).filter(f -> isGrownUp(f, year)).toList();
	}

	/** Who judges crimes: whoever holds an office, or else the most important grown-up. */
	public static Optional<HistoricalFigure> judge(List<HistoricalFigure> people, Residents residents, int year) {
		return among(people, residents, year).stream().findFirst().or(() -> people.stream().filter(f -> isGrownUp(f, year)).findFirst());
	}

	/** Townspeople who can be blamed for a mandate nobody met. */
	public static List<HistoricalFigure> subjects(List<HistoricalFigure> people, Residents residents, int year) {
		return people.stream().filter(f -> !residents.isLeader(f) && isGrownUp(f, year)).toList();
	}

	private static boolean isGrownUp(HistoricalFigure figure, int year) {
		return year - figure.birthYear() >= GROWN_UP;
	}

	/** Name with the title of their office, such as "Queen Amuk Ironbeard". Just the name for anyone else. */
	public static String name(History history, HistoricalFigure figure) {
		String name = Names.title(figure.name());
		for (Entity entity : history.world().entities()) {
			for (Entity.Assignment assignment : entity.assignments()) {
				if (assignment.figureId() != figure.id()) continue;
				String title = entity.positions().stream().filter(p -> p.id() == assignment.positionId()).findFirst()
					.map(p -> p.titleFor(figure.sex())).orElse("");
				if (!title.isBlank()) return Names.title(title) + " " + name;
			}
		}
		return name;
	}
}
