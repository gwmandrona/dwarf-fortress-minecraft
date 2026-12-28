package io.github.gwmandrona.dfworlds.night;

import io.github.gwmandrona.dfworlds.lore.Scribe;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.Creature;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.TreeMap;

/**
 * What the necromancers of a world have made, and where some of it got away. The export names those of its own necromancers.
 * For one whose work nobody wrote down, this makes up what it could have been, always the same for the same necromancer.
 */
public final class Experiments {
	/** World tiles from the place where they were made that they roam. */
	public static final int REACH = 4;
	/** On an event: a necromancer turned living and dead people into something else. */
	public static final String MADE = "hf performed horrible experiments";

	/** A place where a necromancer did this, or lives and will do it. */
	public record Haunt(Site site, int maker, List<Experiment> kinds) {}

	private record Idea(Experiment.Sort sort, String name, String many) {}

	/** {@code %} is the maker's first name. */
	private static final List<Idea> IDEAS = List.of(new Idea(Experiment.Sort.SMALL_FAILURE, "mistake of %", "mistakes of %"), new Idea(Experiment.Sort.SMALL_FAILURE, "%'s scrap", "%'s scraps"),
		new Idea(Experiment.Sort.BEAST, "%'s hound", "%'s hounds"), new Idea(Experiment.Sort.BEAST, "hand of %", "hands of %"), new Idea(Experiment.Sort.LARGE_FAILURE, "disaster of %", "disasters of %"),
		new Idea(Experiment.Sort.LARGE_FAILURE, "%'s shame", "%'s shames"), new Idea(Experiment.Sort.GREAT_BEAST, "%'s creature", "%'s creatures"), new Idea(Experiment.Sort.GREAT_BEAST, "pride of %", "prides of %"));

	private final Map<Integer, Haunt> haunts = new LinkedHashMap<>();

	public Experiments(History history) {
		DfWorld world = history.world();
		Map<Integer, Integer> makers = new TreeMap<>();
		for (HistoricalEvent event : world.events()) {
			if (event.isType(MADE) && history.site(History.id(event, History.SITE)).isPresent()) makers.put(History.id(event, History.SITE), History.id(event, "group_hfid"));
		}
		makersIn(history).forEach((site, maker) -> makers.put(site, maker.id()));
		makers.forEach((site, maker) -> haunts.put(site, new Haunt(world.site(site), maker, kindsOf(world, maker))));
	}

	/** Every living necromancer with a tower, by its site. */
	public static Map<Integer, HistoricalFigure> makersIn(History history) {
		Map<Integer, HistoricalFigure> makers = new TreeMap<>();
		for (Site site : history.world().sites()) {
			if (site.type().contains("tower")) history.livingAt(site.id()).stream().filter(Scribe::isNecromancer).min(Comparator.comparingInt(HistoricalFigure::id)).ifPresent(f -> makers.put(site.id(), f));
		}
		return makers;
	}

	public List<Haunt> haunts() { return List.copyOf(haunts.values()); }
	public Optional<Haunt> at(int site) { return Optional.ofNullable(haunts.get(site)); }

	/** Where the ones that roam this tile come from, if any do. */
	public Optional<Haunt> near(Coord tile) {
		return haunts.values().stream().filter(h -> distance(h.site().coord(), tile) <= REACH).min(Comparator.comparingInt(h -> distance(h.site().coord(), tile)));
	}

	private static int distance(Coord a, Coord b) { return Math.max(Math.abs(a.x() - b.x()), Math.abs(a.y() - b.y())); }

	/** Everything this necromancer made that is not a person, never empty. */
	public static List<Experiment> kindsOf(DfWorld world, int maker) {
		List<Experiment> kinds = new ArrayList<>();
		for (Creature creature : world.creatures()) {
			if (Experiment.makerOf(creature.id()) == maker && Experiment.isMonster(creature.id())) kinds.add(known(creature));
		}
		return kinds.isEmpty() ? invented(world, maker) : kinds.stream().sorted(Comparator.comparing(Experiment::race)).toList();
	}

	private static Experiment known(Creature creature) {
		String name = creature.singular() == null || creature.singular().isBlank() ? "experiment" : creature.singular();
		return new Experiment(creature.id(), Experiment.makerOf(creature.id()), Experiment.sortOf(creature.id()), name, creature.plural() == null || creature.plural().isBlank() ? name + "s" : creature.plural());
	}

	private static List<Experiment> invented(DfWorld world, int maker) {
		// Dice of nearly the same seed fall nearly the same at first, so the seed is spread out.
		Random dice = new Random((world.name().hashCode() * 31L + maker) * 0x9E3779B97F4A7C15L);
		String first = Optional.ofNullable(world.figure(maker)).map(f -> Names.title(f.name())).filter(n -> !n.isEmpty()).map(n -> n.split(" ")[0]).orElse("the dark");
		List<Experiment> kinds = new ArrayList<>();
		// One of each sort, with one of its two names.
		for (int i = 0; i < IDEAS.size(); i += 2) {
			Idea idea = IDEAS.get(i + dice.nextInt(2));
			kinds.add(new Experiment("HFEXP" + Math.max(0, maker) + " E_" + idea.sort().code() + i / 2, maker, idea.sort(), fill(idea.name(), first), fill(idea.many(), first)));
		}
		return List.copyOf(kinds);
	}

	private static String fill(String name, String first) { return name.replace("%", first); }
}
