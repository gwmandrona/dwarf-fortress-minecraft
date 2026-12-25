package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.List;
import java.util.Objects;

/** Words for relatives, and who they are. */
public final class Kin {
	private Kin() {
	}

	/** "her", "his" or "their". */
	public static String whose(HistoricalFigure person) {
		return person.sex() == HistoricalFigure.FEMALE ? "her" : person.sex() == HistoricalFigure.MALE ? "his" : "their";
	}

	public static String word(HistoricalFigure person, String female, String male, String other) {
		return person.sex() == HistoricalFigure.FEMALE ? female : person.sex() == HistoricalFigure.MALE ? male : other;
	}

	public static List<HistoricalFigure> parents(DfWorld world, HistoricalFigure of) { return linked(world, of, "mother", "father"); }
	public static List<HistoricalFigure> children(DfWorld world, HistoricalFigure of) { return linked(world, of, "child"); }
	public static List<HistoricalFigure> spouses(DfWorld world, HistoricalFigure of) { return linked(world, of, "spouse", "deceased spouse"); }

	/** Those who share a parent with someone, the eldest first. */
	public static List<HistoricalFigure> siblings(DfWorld world, HistoricalFigure of) {
		return parents(world, of).stream().flatMap(p -> children(world, p).stream()).filter(c -> c.id() != of.id()).distinct().toList();
	}

	private static List<HistoricalFigure> linked(DfWorld world, HistoricalFigure of, String... types) {
		return of.figureLinks().stream().filter(l -> List.of(types).contains(l.type())).map(l -> world.figure(l.figureId())).filter(Objects::nonNull)
			.distinct().sorted(java.util.Comparator.comparingInt(HistoricalFigure::birthYear)).toList();
	}

	/** What {@code other} is to someone, such as "grandmother", or an empty string if they are not related that closely. */
	public static String relation(DfWorld world, HistoricalFigure person, HistoricalFigure other) {
		List<HistoricalFigure> parents = parents(world, person);
		if (parents.contains(other)) return word(other, "mother", "father", "parent");
		if (parents.stream().anyMatch(p -> parents(world, p).contains(other))) return word(other, "grandmother", "grandfather", "grandparent");
		if (parents(world, other).contains(person)) return word(other, "daughter", "son", "child");
		if (siblings(world, person).contains(other)) return word(other, "sister", "brother", "sibling");
		return spouses(world, person).contains(other) ? word(other, "wife", "husband", "spouse") : "";
	}
}
