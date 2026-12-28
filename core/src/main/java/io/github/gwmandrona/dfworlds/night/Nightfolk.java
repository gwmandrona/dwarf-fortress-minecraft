package io.github.gwmandrona.dfworlds.night;

import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.living.Ages;
import io.github.gwmandrona.dfworlds.model.Creature;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntFunction;

/**
 * Night trolls, who carry people off to their lair and in the end make them like themselves. Dwarf Fortress makes up a few
 * kinds of them for each world, with names such as "gloom troll", and gives them the same ids as bogeymen.
 */
public final class Nightfolk {
	/** What the mod calls one in a world that has none of its own. */
	public static final String TROLL = "NIGHT_TROLL";
	private Nightfolk() {}

	/** True for everything that Dwarf Fortress calls a night creature, bogeymen included. */
	public static boolean isNightCreature(String race) {
		String id = race.toUpperCase(Locale.ROOT);
		return id.startsWith("NIGHT_CREATURE") || id.equals(TROLL);
	}

	public static boolean isTroll(DfWorld world, HistoricalFigure figure) { return figure != null && isTroll(world.creature(figure.race().toUpperCase(Locale.ROOT)), figure.race()); }

	/** @param kind what the export says about the race, or null */
	public static boolean isTroll(Creature kind, String race) { return isNightCreature(race) && (kind == null || !isOther(kind)); }

	/** Bogeymen, nightmares and werebeasts are night creatures too. */
	private static boolean isOther(Creature kind) {
		return kind.flags().stream().anyMatch(f -> f.endsWith("night_creature_bogeyman") || f.endsWith("night_creature_nightmare"))
			|| "bogeyman".equals(kind.singular()) || "nightmare".equals(kind.singular())
			|| kind.singular() != null && kind.singular().startsWith("were");
	}

	/** The kinds of night trolls that this world has. Empty for one without any. */
	public static List<Creature> trollsOf(DfWorld world) {
		return world.creatures().stream().filter(c -> isTroll(c, c.id())).sorted(Comparator.comparing(Creature::id)).toList();
	}

	/** True while a troll is too young to be met. */
	public static boolean isYoung(HistoricalFigure troll, int year) { return troll.birthYear() > 0 && !Ages.isGrown(troll, year); }

	/** Whoever holds this figure in a lair, or -1. It can also be a villain with a cellar. */
	public static int captorOf(HistoricalFigure figure) { return figure.fields().getInt(History.CAPTIVE); }

	/** Everyone alive whom this troll keeps in its lair. */
	public static List<HistoricalFigure> captivesOf(DfWorld world, int troll) {
		return world.figures().stream().filter(f -> f.isAlive() && captorOf(f) == troll).toList();
	}

	/** Their captor, if that is a troll that is still alive. */
	public static Optional<HistoricalFigure> trollHolding(DfWorld world, HistoricalFigure captive) {
		return Optional.ofNullable(world.figure(captorOf(captive))).filter(t -> t.isAlive() && isTroll(world, t));
	}

	/** True if it looks for somebody: it is grown, and has neither a mate nor a captive. */
	public static boolean isLonely(DfWorld world, HistoricalFigure troll) {
		return !isYoung(troll, world.currentYear()) && !hasMate(troll, world::figure) && captivesOf(world, troll.id()).isEmpty();
	}

	/** @param figures finds a figure as it is now, or null */
	public static boolean hasMate(HistoricalFigure troll, IntFunction<HistoricalFigure> figures) {
		return troll.figureLinks().stream().filter(l -> l.type().equals("spouse")).map(l -> figures.apply(l.figureId())).filter(Objects::nonNull).anyMatch(HistoricalFigure::isAlive);
	}

	/** True if this troll would carry off this person. They take grown people of the other sex, and never goblins. */
	public static boolean wants(HistoricalFigure troll, HistoricalFigure person, int year) {
		return person.isAlive() && !person.deity() && !person.force() && !Beasts.isBeast(person) && Ages.isGrown(person, year) && person.sex() >= 0 && person.sex() != troll.sex()
			&& !person.race().equalsIgnoreCase("GOBLIN") && !Curses.isMask(person) && !Curses.isHiding(person) && !Beasts.isGuardian(person)
			&& !person.fields().has(History.CAPTIVE) && person.fields().all("interaction_knowledge").isEmpty();
	}
}
