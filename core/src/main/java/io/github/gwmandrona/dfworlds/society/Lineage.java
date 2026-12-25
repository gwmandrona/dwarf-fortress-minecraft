package io.github.gwmandrona.dfworlds.society;

import io.github.gwmandrona.dfworlds.living.Ages;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Families;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntUnaryOperator;

/** What people make of the family they come from. */
public final class Lineage {
	/** What part of a parent's opinion of a player a child starts with. */
	private static final double SHARE = 0.4;
	private static final int PARENT_SLAIN = -80, KIN_SLAIN = -40;
	/** Less than this is not worth mentioning at home. */
	private static final int SPOKEN_OF = 6;
	private static final int MOST_GRANDPARENTS = 4, MOST_SIBLINGS = 4, MOST_CHILDREN = 6;

	/**
	 * Someone in a family tree.
	 *
	 * @param generation 2 for grandparents, 1 for parents, 0 for siblings and spouses, -1 for children
	 * @param relation   such as "mother"
	 * @param detail     such as "weaver, 43", or "died in 134"
	 */
	public record Relative(int generation, String name, String relation, String detail, boolean alive) {
	}

	private Lineage() {
	}

	private static String mine(HistoricalFigure other, String word) { return "my " + word + ", " + Names.within(other.name()); }

	/**
	 * What someone thinks of a player they never dealt with, because of what their family went through.
	 *
	 * @param slain   figures whom the player killed
	 * @param opinion what each figure thinks of the player, 0 for strangers
	 */
	public static Regard upbringing(DfWorld world, HistoricalFigure person, Set<Integer> slain, IntUnaryOperator opinion) {
		List<HistoricalFigure> parents = Kin.parents(world, person);
		for (HistoricalFigure parent : parents) {
			if (slain.contains(parent.id())) return blames(world, person, parent, PARENT_SLAIN);
		}
		List<HistoricalFigure> others = new ArrayList<>(Kin.siblings(world, person));
		parents.forEach(p -> others.addAll(Kin.parents(world, p)));
		for (HistoricalFigure other : others) {
			if (slain.contains(other.id())) return blames(world, person, other, KIN_SLAIN);
		}
		HistoricalFigure closest = parents.stream().max(Comparator.comparingInt(p -> Math.abs(opinion.applyAsInt(p.id())))).orElse(null);
		int score = closest == null ? 0 : (int) (opinion.applyAsInt(closest.id()) * SHARE);
		if (Math.abs(score) < SPOKEN_OF) return Regard.NEW;
		String who = Names.sentences(mine(closest, Kin.relation(world, person, closest)));
		return Regard.NEW.change(score, who + (score > 0 ? ", told me about you." : ", warned me about you."));
	}

	private static Regard blames(DfWorld world, HistoricalFigure person, HistoricalFigure dead, int score) {
		return Regard.NEW.change(score, "You killed " + mine(dead, Kin.relation(world, person, dead)) + ".");
	}

	/** What they say to a player who did that, such as "You killed my father, Urist. I was 7 years old.". Empty if it is nothing of the kind. */
	public static Optional<String> accusation(History history, HistoricalFigure person, Regard regard, Set<Integer> slain) {
		String blame = regard.memories().stream().filter(m -> m.startsWith("You killed my")).findFirst().orElse(null);
		if (blame == null) return Optional.empty();
		HistoricalEvent death = history.world().events().stream().filter(e -> e.isType("hf died") && slain.contains(e.fields().getInt("hfid")))
			.filter(e -> blame.contains(Names.within(history.world().figure(e.fields().getInt("hfid")).name()))).findFirst().orElse(null);
		int age = death == null ? -1 : death.year() - person.birthYear();
		String then = age == 0 ? " I was not a year old." : age > 0 && age < Ages.ADULT ? " I was " + age + (age == 1 ? " year" : " years") + " old." : "";
		boolean heir = death != null && inheritedOffice(history, person).filter(e -> e.fields().getInt(Events.HEIR_OF) == death.fields().getInt("hfid")).isPresent();
		return Optional.of(blame + then + (heir ? " Now I sit where they sat, and I have not forgotten." : " I have not forgotten."));
	}

	/** How they came to their work or office, as sentences. Empty if their family has nothing to do with it. */
	public static String calling(History history, HistoricalFigure person) {
		DfWorld world = history.world();
		HistoricalEvent office = inheritedOffice(history, person).orElse(null);
		if (office != null) {
			HistoricalFigure child = world.figure(office.fields().getInt(Events.REGENT_FOR)), before = world.figure(office.fields().getInt(Events.HEIR_OF));
			if (child != null && child.isAlive()) return "I only rule until " + Names.within(child.name()) + " is old enough.";
			String word = before == null ? "" : Kin.relation(world, person, before);
			if (!word.isEmpty()) return "I hold the office of " + mine(before, word) + ".";
		}
		if (Families.ELDER.equals(person.associatedType())) {
			return last(world, e -> e.isType(Events.HANDED_ON) && e.fields().getInt(Events.TEACHER) == person.id()).map(e -> world.figure(e.fields().getInt("hfid")))
				.map(heir -> Names.sentences(mine(heir, Kin.relation(world, person, heir)) + ", does my work now. My hands have earned their rest.")).orElse("");
		}
		if (!Ages.isGrown(person, world.currentYear())) {
			return Kin.parents(world, person).stream().filter(p -> p.isAlive() && !Goods.tradeOf(p).isEmpty()).findFirst()
				.map(p -> (world.currentYear() - person.birthYear() < 8 ? "I watch " : "I help ") + mine(p, Kin.relation(world, person, p)) + ", at work. One day I will do it myself.").orElse("");
		}
		return last(world, e -> (e.isType(Events.HANDED_ON) || e.isType(Events.GREW_UP)) && e.fields().getInt("hfid") == person.id()).map(e -> {
			HistoricalFigure teacher = world.figure(e.fields().getInt(Events.TEACHER));
			if (teacher == null) return "";
			String who = mine(teacher, Kin.relation(world, person, teacher));
			return e.isType(Events.HANDED_ON) ? "I do the work of " + who + ", now." : "I learned my trade from " + who + ".";
		}).orElse("");
	}

	private static Optional<HistoricalEvent> last(DfWorld world, java.util.function.Predicate<HistoricalEvent> which) {
		return world.events().stream().filter(which).reduce((a, b) -> b);
	}

	/** How they got an office that they still hold, if someone in their family had it before or will have it after them. */
	private static Optional<HistoricalEvent> inheritedOffice(History history, HistoricalFigure person) {
		return last(history.world(), e -> e.isType("add hf entity link") && e.fields().getInt("hfid") == person.id()
			&& (e.fields().getInt(Events.HEIR_OF) >= 0 || e.fields().getInt(Events.REGENT_FOR) >= 0)
			&& history.entity(e.fields().getInt("civ_id")).filter(g -> g.assignments().stream()
				.anyMatch(a -> a.id() == e.fields().getInt("assignment_id") && a.figureId() == person.id())).isPresent());
	}

	/** The closest family, the oldest generation first. */
	public static List<Relative> tree(History history, HistoricalFigure person) {
		DfWorld world = history.world();
		List<HistoricalFigure> parents = Kin.parents(world, person);
		List<Relative> tree = new ArrayList<>();
		parents.stream().flatMap(p -> Kin.parents(world, p).stream()).distinct().limit(MOST_GRANDPARENTS).forEach(f -> tree.add(relative(world, person, f, 2)));
		parents.forEach(f -> tree.add(relative(world, person, f, 1)));
		Kin.spouses(world, person).stream().sorted(Comparator.comparing(f -> !f.isAlive())).limit(1).forEach(f -> tree.add(relative(world, person, f, 0)));
		Kin.siblings(world, person).stream().sorted(Comparator.comparing(f -> !f.isAlive())).limit(MOST_SIBLINGS).forEach(f -> tree.add(relative(world, person, f, 0)));
		Kin.children(world, person).stream().sorted(Comparator.comparing(f -> !f.isAlive())).limit(MOST_CHILDREN).forEach(f -> tree.add(relative(world, person, f, -1)));
		return tree;
	}

	private static Relative relative(DfWorld world, HistoricalFigure person, HistoricalFigure other, int generation) {
		return new Relative(generation, Names.title(other.name()), Kin.relation(world, person, other), detail(world, other), other.isAlive());
	}

	/** Such as "weaver, 43". */
	public static String detail(DfWorld world, HistoricalFigure of) {
		if (!of.isAlive()) return "died in " + of.deathYear();
		String job = of.associatedType() == null || of.associatedType().isBlank() || of.associatedType().equalsIgnoreCase("standard") || !Ages.isGrown(of, world.currentYear())
			? "" : Names.race(of.associatedType());
		// Those who were there before time began do not know how old they are.
		String age = of.birthYear() < 0 ? "" : String.valueOf(world.currentYear() - of.birthYear());
		return job.isEmpty() ? age.isEmpty() ? "" : "age " + age : age.isEmpty() ? job : job + ", " + age;
	}
}
