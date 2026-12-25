package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.living.Families;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Who is close to whom. Family and most friends come from the export. It names few ties inside one town, so neighbours
 * without any get some friends and rivals, always the same ones.
 */
public final class Ties {
	/** Of each 100 pairs of neighbours who are nothing to each other in the export. */
	private static final int FRIENDS = 11;
	private static final int RIVALS = 4;
	/** A quarrel that a parent began. */
	private static final String FEUD = "family foe";

	/** Those named in one answer. */
	private static final int MOST_FAMILY = 4;
	private static final int MOST_FRIENDS = 2;

	private Ties() {}

	/** What someone says about the people who matter to them, one sentence for each. */
	public static List<String> describe(History history, List<Tie> ties) {
		return named(history, ties).stream().map(t -> {
			String name = history.figureName(t.other());
			return t.kind().isFamily() ? "My " + t.word() + " is " + name + (isAlive(history, t) ? "." : ", who is dead.")
				: t.kind() == Tie.Kind.FRIEND ? Names.sentences(name + " is a good friend.") : t.word().equals(FEUD) ? inherited(name) : "Do not get me started on " + name + ".";
		}).toList();
	}

	private static String inherited(String name) { return Names.sentences(name + " and my family have a quarrel that is older than I am."); }

	/** Those whom {@link #describe} names. */
	public static List<Tie> named(History history, List<Tie> ties) {
		List<Tie> named = new ArrayList<>();
		ties.stream().filter(t -> t.kind().isFamily()).sorted(Comparator.comparing(t -> !isAlive(history, t))).limit(MOST_FAMILY).forEach(named::add);
		ties.stream().filter(t -> t.kind() == Tie.Kind.FRIEND && isAlive(history, t)).limit(MOST_FRIENDS).forEach(named::add);
		ties.stream().filter(t -> t.kind() == Tie.Kind.GRUDGE && isAlive(history, t)).limit(1).forEach(named::add);
		return named;
	}

	private static boolean isAlive(History history, Tie tie) {
		return history.figure(tie.other()).filter(HistoricalFigure::isAlive).isPresent();
	}

	/**
	 * Family first, then friends, then grudges. The dead are among them.
	 *
	 * @param neighbours the people of the same town, who may include the person
	 */
	public static List<Tie> of(History history, HistoricalFigure person, Collection<HistoricalFigure> neighbours) {
		Map<Integer, Tie> ties = new LinkedHashMap<>();
		for (HistoricalFigure.FigureLink link : person.figureLinks()) {
			add(ties, history, person, kindOf(link.type()), link.figureId(), "");
		}
		for (HistoricalFigure.Relationship tie : person.relationships()) {
			add(ties, history, person, kindOf(tie.type()), tie.figureId(), tie.type());
		}
		for (HistoricalFigure other : neighbours) {
			if (other.id() == person.id()) continue;
			// Some ties are only recorded with one of the two.
			for (HistoricalFigure.FigureLink link : other.figureLinks()) {
				if (link.figureId() == person.id()) add(ties, history, person, kindOf(link.type()).map(Ties::inverse), other.id(), "");
			}
			for (HistoricalFigure.Relationship tie : other.relationships()) {
				if (tie.figureId() == person.id()) add(ties, history, person, kindOf(tie.type()), other.id(), tie.type());
			}
			if (shareParent(person, other)) add(ties, history, person, Optional.of(Tie.Kind.SIBLING), other.id(), "");
			if (ties.containsKey(other.id())) continue;
			int luck = luck(person.id(), other.id());
			if (luck < FRIENDS) ties.put(other.id(), new Tie(Tie.Kind.FRIEND, other.id(), "friend", false));
			else if (luck >= 100 - RIVALS) ties.put(other.id(), new Tie(Tie.Kind.GRUDGE, other.id(), "rival", false));
		}
		return ties.values().stream().sorted(Comparator.comparing(Tie::kind)).toList();
	}

	private static void add(Map<Integer, Tie> ties, History history, HistoricalFigure person, Optional<Tie.Kind> kind, int id, String type) {
		HistoricalFigure other = history.world().figure(id);
		if (kind.isEmpty() || other == null || id == person.id() || other.deity() || other.force()) return;
		// Hating a dragon is not a matter between neighbours.
		if (kind.get() == Tie.Kind.GRUDGE && Beasts.isBeast(other)) return;
		ties.putIfAbsent(id, new Tie(kind.get(), id, word(kind.get(), other, type), true));
	}

	/** Dwarf Fortress has many names for these. Unknown ones, and those that ended, count for nothing. */
	private static Optional<Tie.Kind> kindOf(String raw) {
		String type = raw == null ? "" : raw.toLowerCase(Locale.ROOT).replace('_', ' ');
		if (type.startsWith("former")) return Optional.empty();
		return switch (type) {
			case "spouse", "deceased spouse" -> Optional.of(Tie.Kind.SPOUSE);
			case "lover" -> Optional.of(Tie.Kind.LOVER);
			case "mother", "father" -> Optional.of(Tie.Kind.PARENT);
			case "child" -> Optional.of(Tie.Kind.CHILD);
			case "companion", "master", "apprentice" -> Optional.of(Tie.Kind.FRIEND);
			default -> type.contains("grudge") || type.contains("rival") || type.contains("obsession") ? Optional.of(Tie.Kind.GRUDGE)
				: type.contains("friend") || type.contains("buddy") ? Optional.of(Tie.Kind.FRIEND) : Optional.empty();
		};
	}

	private static Tie.Kind inverse(Tie.Kind kind) {
		return switch (kind) {
			case PARENT -> Tie.Kind.CHILD;
			case CHILD -> Tie.Kind.PARENT;
			default -> kind;
		};
	}

	private static String word(Tie.Kind kind, HistoricalFigure other, String type) {
		boolean female = other.sex() == HistoricalFigure.FEMALE, male = other.sex() == HistoricalFigure.MALE;
		return switch (kind) {
			case SPOUSE -> female ? "wife" : male ? "husband" : "spouse";
			case LOVER -> "love";
			case PARENT -> female ? "mother" : male ? "father" : "parent";
			case CHILD -> female ? "daughter" : male ? "son" : "child";
			case SIBLING -> female ? "sister" : male ? "brother" : "sibling";
			case FRIEND -> type.contains("childhood") ? "childhood friend" : type.contains("war") ? "friend from the war" : "friend";
			case GRUDGE -> type.equals(Families.FEUD_TIE) ? FEUD : "rival";
		};
	}

	private static boolean shareParent(HistoricalFigure a, HistoricalFigure b) {
		return a.figureLinks().stream().filter(l -> kindOf(l.type()).filter(k -> k == Tie.Kind.PARENT).isPresent())
			.anyMatch(l -> b.figureLinks().stream().anyMatch(o -> o.figureId() == l.figureId() && o.type().equals(l.type())));
	}

	/** From 0 to 99, the same whichever of the two asks. */
	private static int luck(int a, int b) {
		long mixed = (Math.min(a, b) * 0x9E3779B97F4A7C15L ^ Math.max(a, b)) * 0xBF58476D1CE4E5B9L;
		return (int) Long.remainderUnsigned(mixed ^ mixed >>> 31, 100);
	}
}
