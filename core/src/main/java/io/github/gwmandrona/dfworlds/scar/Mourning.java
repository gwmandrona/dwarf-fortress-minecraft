package io.github.gwmandrona.dfworlds.scar;

import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Kin;
import java.util.List;
import java.util.stream.Stream;

/** Who still thinks of the dead. */
public final class Mourning {
	private Mourning() {}

	/** Everyone close to someone, dead or alive: first their spouse, then children, parents, siblings and grandchildren. */
	public static List<HistoricalFigure> closeTo(DfWorld world, HistoricalFigure person) {
		return Stream.of(Kin.spouses(world, person), Kin.children(world, person), Kin.parents(world, person), Kin.siblings(world, person),
				Kin.children(world, person).stream().flatMap(c -> Kin.children(world, c).stream()).toList())
			.flatMap(List::stream).distinct().toList();
	}

	/** Those who live, the closest first. */
	public static List<HistoricalFigure> of(DfWorld world, int dead) {
		HistoricalFigure person = world.figure(dead);
		return person == null ? List.of() : closeTo(world, person).stream().filter(HistoricalFigure::isAlive).toList();
	}

	/** True if someone close to the dead was alive in this year. It stays the same however history goes on. */
	static boolean isMissed(DfWorld world, int dead, int year) {
		HistoricalFigure person = world.figure(dead);
		return person != null && closeTo(world, person).stream().anyMatch(f -> f.birthYear() <= year && (f.isAlive() || f.deathYear() >= year));
	}

	/** What the dead was to them, such as "grandmother", or "relative" where the export knows no closer word. */
	public static String relation(DfWorld world, HistoricalFigure mourner, HistoricalFigure dead) {
		String word = Kin.relation(world, mourner, dead);
		if (!word.isEmpty()) return word;
		return Kin.children(world, mourner).stream().anyMatch(c -> Kin.children(world, c).contains(dead)) ? Kin.word(dead, "granddaughter", "grandson", "grandchild") : "relative";
	}
}
