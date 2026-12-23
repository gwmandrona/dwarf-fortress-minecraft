package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Finds the person a town goes to with its wounds. */
public final class Healers {
	private static final Set<String> SKILLS = Set.of("DIAGNOSE", "SURGERY", "SET_BONE", "SUTURE", "DRESS_WOUNDS");
	private static final int GROWN_UP = 18;

	private Healers() {}

	/**
	 * Whoever knows most about healing. If nobody ever learned it, someone without an office does what they can, so that
	 * every town with people can help.
	 *
	 * @param people those who are there now
	 */
	public static Optional<HistoricalFigure> among(List<HistoricalFigure> people, Residents residents, int year) {
		return people.stream().filter(f -> year - f.birthYear() >= GROWN_UP)
			.min(Comparator.comparingInt((HistoricalFigure f) -> -experience(f)).thenComparing(residents::isLeader)
				.thenComparingInt(HistoricalFigure::id));
	}

	static int experience(HistoricalFigure figure) {
		return figure.skills().stream().filter(s -> SKILLS.contains(s.name())).mapToInt(HistoricalFigure.Skill::totalXp).sum();
	}
}
