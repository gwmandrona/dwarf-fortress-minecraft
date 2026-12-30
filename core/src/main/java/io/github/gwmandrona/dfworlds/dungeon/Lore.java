package io.github.gwmandrona.dfworlds.dungeon;

import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/** What history knows of those who lie or live in the wild places of a world, and what is carved into their walls. Goes through history once. */
public final class Lore {
	/** Dwarf Fortress writes this when somebody is laid to rest in a place of their own. */
	private static final String BURIED = "change hf body state";
	private static final String[] ABOUT = {"hfid", "slayer_hfid", "attacker_hfid", "hist_figure_id", "hist_fig_id", "group_hfid", "histfig", "ruler_hfid", "trickster_hfid"};
	private static final int LEVERS = 4;

	/** Somebody who was laid to rest here. */
	public record Burial(HistoricalFigure figure, int year) {}

	private final History history;
	private final Teller teller;
	private final Map<Integer, List<Burial>> burials = new HashMap<>();
	private final Map<Integer, List<HistoricalEvent>> lives = new HashMap<>();

	public Lore(History history) {
		this.history = history;
		teller = new Teller(history);
		for (Site site : history.world().sites()) {
			List<Burial> here = burials(history, site.id());
			if (!here.isEmpty()) burials.put(site.id(), here);
		}
		Set<Integer> known = new HashSet<>();
		burials.values().forEach(all -> all.forEach(b -> known.add(b.figure().id())));
		for (Site site : history.world().sites()) {
			if (SiteFate.of(history, site).kind() != SiteFate.Kind.WILD) continue;
			history.livingAt(site.id()).forEach(f -> known.add(f.id()));
			keeperOf(history, site).ifPresent(f -> known.add(f.id()));
		}
		for (HistoricalEvent event : history.world().events()) {
			Set<Integer> named = new HashSet<>();
			for (String key : ABOUT) {
				int id = event.fields().getInt(key);
				if (known.contains(id) && named.add(id)) lives.computeIfAbsent(id, k -> new ArrayList<>()).add(event);
			}
		}
	}

	public History history() { return history; }

	/** Who was laid to rest in a place, the first one first. */
	public static List<Burial> burials(History history, int site) {
		List<Burial> here = new ArrayList<>();
		for (HistoricalEvent event : history.eventsAt(site)) {
			if (!event.isType(BURIED) || !History.text(event, "body_state").equals("entombed at site")) continue;
			HistoricalFigure dead = history.world().figure(History.id(event, "hfid"));
			if (dead == null || dead.isAlive() || dead.name().isBlank()) continue;
			if (here.stream().noneMatch(b -> b.figure().id() == dead.id())) here.add(new Burial(dead, event.year()));
		}
		return here;
	}

	/** Who really lies in this place, the first one first. */
	public List<Burial> buriedAt(int site) { return burials.getOrDefault(site, List.of()); }

	/** The demon who left a slab in a vault. It may be dead by now. */
	public static Optional<HistoricalFigure> keeperOf(History history, Site site) {
		for (Artifact artifact : history.world().artifacts()) {
			if (artifact.siteId() != site.id()) continue;
			for (HistoricalEvent event : history.eventsAbout(artifact)) {
				int id = History.id(event, "hist_figure_id", "hfid", "hist_fig_id");
				if (id >= 0 && history.world().figure(id) != null) return history.figure(id);
			}
		}
		return Optional.empty();
	}

	/** Whom the last room belongs to: the greatest of the dead, whoever left the slab, or what lives there. */
	Optional<HistoricalFigure> lordOf(Site site, Make make) {
		if (make == Make.VAULT) return keeperOf(history, site);
		if (make == Make.TOMB) {
			return buriedAt(site.id()).stream().max(Comparator.comparingInt((Burial b) -> offices(b.figure()).size()).thenComparingInt(b -> life(b.figure().id()).size())
				.thenComparing(Comparator.comparingInt((Burial b) -> b.figure().id()).reversed())).map(Burial::figure);
		}
		return occupant(history, site);
	}

	/** Who lives in a lair, a labyrinth or a place older than history right now, the most dreadful one first. */
	public static Optional<HistoricalFigure> occupant(History history, Site site) {
		return history.livingAt(site.id()).stream().filter(f -> f.isAlive() && (Beasts.isBeast(f) || Beasts.isGuardian(f)))
			.max(Comparator.comparingInt((HistoricalFigure f) -> Beasts.guardianRank(f)).thenComparingInt(f -> history.killsBy(f.id()).size()).thenComparing(Comparator.comparingInt(HistoricalFigure::id).reversed()));
	}

	/** Peoples and towns that somebody ruled or served in an office. */
	private List<String> offices(HistoricalFigure figure) {
		Set<String> all = new LinkedHashSet<>();
		for (HistoricalEvent event : life(figure.id())) {
			if (event.isType("add hf entity link") && History.text(event, "link").equals("position")) {
				String office = History.text(event, "position"), of = history.entityName(History.id(event, "civ_id", "civ"));
				all.add((office.isBlank() ? "leader" : Names.race(office)) + " of " + of);
			}
		}
		return List.copyOf(all);
	}

	private List<HistoricalEvent> life(int figure) { return lives.getOrDefault(figure, List.of()); }

	/** The most remarkable things that somebody did or lived through, in order of time. */
	private List<String> deeds(int figure, int most) {
		List<String> told = new ArrayList<>();
		life(figure).stream().filter(e -> !e.isType(BURIED) && teller.tell(e).isPresent())
			.sorted(Comparator.comparingInt(Teller::weight).reversed().thenComparing(History.ORDER)).limit(most).sorted(History.ORDER)
			.forEach(e -> told.add(teller.tell(e).orElseThrow()));
		return told;
	}

	/** What stands on a grave. */
	String epitaph(HistoricalFigure dead, int buried) {
		List<String> offices = offices(dead);
		String life = dead.birthYear() > 0 ? "Born in the year " + dead.birthYear() + ", died in the year " + dead.deathYear() + "." : "Died in the year " + dead.deathYear() + ".";
		return "Here lies " + history.figureName(dead.id()) + ", " + Names.race(dead) + (offices.isEmpty() ? "" : ", " + offices.getLast()) + ". " + life
			+ (buried >= 0 ? " Laid to rest here in the year " + buried + "." : "");
	}

	/** What is written along the walls, one after the other. Never empty. */
	List<String> walls(Site site, Make make, HistoricalFigure lord) {
		List<String> all = new ArrayList<>();
		String name = history.siteName(site.id());
		String builder = site.civId() >= 0 ? history.entityName(site.civId()) : "";
		switch (make) {
			case TOMB -> {
				all.add(Names.sentences(name + " is a place of the dead" + (builder.isEmpty() ? "." : ", cut from the rock by " + builder + ".")));
				if (lord == null) all.add("Whoever lies here had a name once. It was hacked out of the stone.");
			}
			case VAULT -> {
				all.add(Names.sentences(name + " was closed so that nobody would ever read what lies in it."));
				if (lord != null) {
					String who = history.figureName(lord.id());
					all.add(Names.sentences(who + " came up from the underworld, and was bound by a name. That name is written on a slab, and the slab is here."));
					all.add(lord.isAlive() ? Names.sentences(who + " still walks the world, and fears nothing but the slab.") : Names.sentences(who + " died in the year " + lord.deathYear() + ". What was set to guard the slab was never told."));
				}
			}
			case MAZE -> all.add(lord == null ? Names.sentences(name + " was built to keep something in. It is not here any more.")
				: Names.sentences(name + " was built around " + history.figureName(lord.id()) + ", " + Names.withArticle(Names.race(lord)) + ", so that it would never find the way out."));
			case LOST -> all.add(lord == null ? Names.sentences(name + " is older than history. Whoever watched over it is gone.")
				: Names.sentences(name + " is older than history. " + history.figureName(lord.id()) + " was set to watch over it, and does not age or tire."));
			case DEN -> all.add("Claws have scratched this stone.");
		}
		if (lord != null) all.addAll(deeds(lord.id(), 5));
		teller.storyOf(site, 6).stream().filter(line -> !all.contains(line)).forEach(all::add);
		return all;
	}

	/** Those who were killed by whoever lives here, the last ones first. */
	List<String> victims(HistoricalFigure lord, int most) {
		if (lord == null) return List.of();
		return history.killsBy(lord.id()).stream().filter(e -> history.figure(History.id(e, History.VICTIM)).filter(f -> !f.name().isBlank()).isPresent())
			.sorted(History.ORDER.reversed()).limit(most).map(e -> teller.tell(e).orElse("")).filter(s -> !s.isEmpty()).toList();
	}

	/** A riddle that can be solved with what stands on the walls and graves of the same place. Null if history knows too little. */
	Riddle riddle(Site site, Make make, HistoricalFigure lord, Random random) {
		List<Burial> dead = buriedAt(site.id()).stream().filter(distinctYears()).limit(LEVERS).toList();
		if (make == Make.TOMB && dead.size() >= 2) {
			List<Burial> mixed = new ArrayList<>(dead);
			java.util.Collections.shuffle(mixed, random);
			if (mixed.equals(dead)) java.util.Collections.reverse(mixed);
			List<Burial> order = dead.stream().sorted(Comparator.comparingInt(Burial::year)).toList();
			return new Riddle("We came here one after the other. Greet us in the same order, the first one first.",
				mixed.stream().map(b -> history.figureName(b.figure().id())).toList(), order.stream().map(mixed::indexOf).toList(), "The year in which each of them was laid to rest is written on their graves.");
		}
		if (make == Make.TOMB && !dead.isEmpty()) {
			return year("In which year was I laid to rest?", dead.getFirst().year(), random, "It is written on the grave.");
		}
		if (make == Make.MAZE && lord != null && !history.killsBy(lord.id()).isEmpty()) {
			int count = history.killsBy(lord.id()).size();
			return year("How many came to " + history.figureName(lord.id()) + " and never left?", count, random, "Somebody counted them on the wall.");
		}
		if (lord == null || lord.name().isBlank()) return null;
		String right = history.figureName(lord.id());
		Set<String> names = new LinkedHashSet<>();
		names.add(right);
		List<HistoricalFigure> others = history.world().figures().stream().filter(f -> f.id() != lord.id() && !f.name().isBlank() && f.race().equalsIgnoreCase(lord.race())).toList();
		if (others.size() < LEVERS) others = history.world().figures().stream().filter(f -> f.id() != lord.id() && !f.name().isBlank()).toList();
		for (int i = 0; i < 40 && names.size() < LEVERS && !others.isEmpty(); i++) names.add(history.figureName(others.get(random.nextInt(others.size())).id()));
		if (names.size() < 3) return null;
		return choice(make == Make.VAULT ? "Whose name is kept here?" : "Who was set to watch over this place?", right, names, random, "The name is carved into the walls nearer to the stair.");
	}

	/** Two who were buried in the same year cannot be put in order. */
	private static java.util.function.Predicate<Burial> distinctYears() {
		Set<Integer> years = new HashSet<>();
		return b -> years.add(b.year());
	}

	private static Riddle year(String question, int right, Random random, String clue) {
		Set<String> answers = new LinkedHashSet<>();
		answers.add(String.valueOf(right));
		while (answers.size() < LEVERS) answers.add(String.valueOf(Math.max(1, right + random.nextInt(25) - 12)));
		return choice(question, String.valueOf(right), answers, random, clue);
	}

	private static Riddle choice(String question, String right, Collection<String> answers, Random random, String clue) {
		List<String> mixed = new ArrayList<>(answers);
		java.util.Collections.shuffle(mixed, random);
		return new Riddle(question, List.copyOf(mixed), List.of(mixed.indexOf(right)), clue);
	}
}
