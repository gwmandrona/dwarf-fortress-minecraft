package io.github.gwmandrona.dfworlds.living;

import static io.github.gwmandrona.dfworlds.living.Events.*;

import io.github.gwmandrona.dfworlds.model.Creature;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.night.Experiment;
import io.github.gwmandrona.dfworlds.night.Experiments;
import io.github.gwmandrona.dfworlds.night.Nightfolk;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import java.util.*;

/**
 * What happens at night, far from any player: trolls carry people off, turn them into trolls after a while and have children
 * with them, and necromancers make things that get away.
 *
 * <p>It has dice of its own, so everything else in history goes as it would without it.
 */
final class Trolls {
	/** World tiles that a troll goes to find somebody. */
	static final int REACH = 9;
	/** Chance in a season that a lonely troll takes someone, that a captive is turned, and that two trolls have a child. */
	private static final double TAKES = 0.07, TURNS = 0.15, BREEDS = 0.02;
	/** Chance in a season that people hunt a troll down. */
	private static final double DIES = 0.012;
	/** Seasons that a captive is safe from being turned, so that somebody can come for them. */
	private static final int GRACE = 4;
	/** How many times as likely a troll strikes near a player. */
	private static final double IN_SIGHT = 2;
	private static final int NEAR = 5;
	/** Chance in a season that a troll settles in a world that has none, and in one that has too few. */
	private static final double FIRST = 0.5, NEXT = 0.1;
	private static final int TOWNS_PER_TROLL = 12, MOST_NEW = 4, MOST_IN_LAIR = 4;
	/** Lairs and ruins that they leave to others. */
	private static final int SPARE = 3;
	/** Chance in a season that a necromancer experiments, that one of the results settles somewhere, and how many of those there may be. */
	private static final double MAKES = 0.06, ESCAPES = 0.5;
	private static final int MOST_ESCAPED = 1;

	private final Chronicler writer;
	private final Present present;
	private final int atExport;
	/** How active they are, or null if nobody is taken and nothing is made. */
	private Strength strength = Strength.USUAL;

	/** @param atExport how many lived when the export was made */
	Trolls(Chronicler writer, Present present, int atExport) {
		this.writer = writer;
		this.present = present;
		this.atExport = atExport;
	}

	void set(Strength strength) { this.strength = strength; }

	void season(Random dice, Set<Integer> stage) {
		release("");
		if (strength == null) return;
		List<HistoricalFigure> trolls = trolls();
		for (HistoricalFigure troll : trolls) live(present.figure(troll.id()), trolls.size() < 2 * wanted(), dice, stage);
		release("");
		settle(trolls.size(), dice);
		experiment(dice);
	}

	/** Everyone of them who has a home, by id. */
	private List<HistoricalFigure> trolls() {
		return List.copyOf(present.inhabited()).stream().flatMap(s -> present.livingAt(s).stream()).map(present::figure).filter(f -> f.isAlive() && isTroll(f))
			.sorted(Comparator.comparingInt(HistoricalFigure::id)).toList();
	}

	boolean isTroll(HistoricalFigure figure) { return figure != null && Nightfolk.isTroll(kindOf(figure.race()), figure.race()); }

	private Creature kindOf(String race) { return writer.history().world().creature(race.toUpperCase(Locale.ROOT)); }

	/** So many that people fear the night, but never so many that a small world belongs to them. */
	private int wanted() { return Math.max(Math.clamp(1 + towns().size() / TOWNS_PER_TROLL, 1, MOST_NEW), atExport / 2); }

	/** Whoever was held by someone who is dead now goes home. {@code player} killed them, or is empty. */
	void release(String player) {
		new TreeMap<>(present.captives()).forEach((figure, captive) -> {
			HistoricalFigure captor = present.figure(captive.villain());
			if (captor != null && !captor.isAlive() && (player.isEmpty() || isTroll(captor))) release(figure, player);
		});
	}

	/** A captive gets away. */
	void release(int figure, String player) {
		Present.Captive captive = present.captives().get(figure);
		if (captive == null) return;
		Object[] fields = {"hfid", figure, "site_id", homeFor(captive), "captor_hfid", captive.villain()};
		writer.happen(FREED, player.isEmpty() ? fields : Chronicler.and(fields, PLAYER, player));
	}

	/** Where they came from, or the nearest town if nobody lives there any more. */
	private int homeFor(Present.Captive captive) {
		if (present.people(captive.home()) > 0) return captive.home();
		Site before = present.site(captive.home() >= 0 ? captive.home() : present.homeOf(captive.villain()));
		return towns().stream().min(Comparator.comparingInt((Site s) -> before == null ? 0 : Ambitions.distance(s, before)).thenComparingInt(Site::id)).map(Site::id).orElse(-1);
	}

	private List<Site> towns() {
		return present.sites().stream().filter(s -> present.holderOf(s) >= 0 && present.people(s.id()) > 0 && !Outlaws.isCamp(s) && !present.isPlayersOwn(s.id())
			&& !present.entity(present.holderOf(s)).race().equalsIgnoreCase("GOBLIN")).toList();
	}

	/** @param mayBreed false if there are enough of them already */
	private void live(HistoricalFigure troll, boolean mayBreed, Random dice, Set<Integer> stage) {
		if (Nightfolk.isYoung(troll, present.year()) || writer.shield().figures().contains(troll.id())) return;
		Site lair = present.site(present.homeOf(troll.id()));
		// One that lives among people has made its peace with them.
		if (lair == null || present.people(lair.id()) > 0) return;
		if (dice.nextDouble() < DIES && isHuntedDown(troll, lair, dice)) return;
		if (Nightfolk.hasMate(troll, present::figure)) {
			boolean mother = troll.sex() == HistoricalFigure.FEMALE;
			if (mother && mayBreed && present.livingAt(lair.id()).size() < MOST_IN_LAIR && dice.nextDouble() < BREEDS) breed(troll, lair, dice);
			return;
		}
		Integer captive = new TreeMap<>(present.captives()).entrySet().stream().filter(e -> e.getValue().villain() == troll.id()).map(Map.Entry::getKey).findFirst().orElse(null);
		if (captive != null) {
			boolean ready = present.seasons() - present.captives().get(captive).since() >= GRACE;
			if (ready && !writer.shield().figures().contains(captive) && dice.nextDouble() < strength.odds(TURNS)) turn(troll, present.figure(captive), lair);
			return;
		}
		boolean near = stage.stream().map(present::site).filter(Objects::nonNull).anyMatch(s -> Ambitions.distance(s, lair) <= NEAR);
		if (dice.nextDouble() >= strength.odds(TAKES) * (near ? IN_SIGHT : 1)) return;
		List<Site> towns = towns().stream().filter(s -> Ambitions.distance(s, lair) <= REACH && !writer.isSafe(s)).toList();
		if (towns.isEmpty()) return;
		Site town = towns.get(dice.nextInt(towns.size()));
		List<HistoricalFigure> wanted = writer.grown(town.id()).stream().filter(f -> Nightfolk.wants(troll, f, present.year()) && !writer.holdsOffice(f)
			&& present.plots().stream().noneMatch(p -> p.involves(f.id()))).toList();
		if (!wanted.isEmpty()) take(troll, wanted.get(dice.nextInt(wanted.size())), town.id());
	}

	private boolean isHuntedDown(HistoricalFigure troll, Site lair, Random dice) {
		List<HistoricalFigure> hunters = writer.soldiers(towns().stream().filter(s -> Ambitions.distance(s, lair) <= REACH).toList()).stream().filter(f -> !writer.holdsOffice(f)).toList();
		return !writer.isSafe(lair) && !hunters.isEmpty() && writer.kill(troll, hunters.get(dice.nextInt(hunters.size())), lair.id(), "struck");
	}

	/** Does nothing if it makes no sense any more. */
	void take(HistoricalFigure troll, HistoricalFigure victim, int town) {
		if (!isTroll(troll) || !troll.isAlive() || victim == null || !victim.isAlive() || present.captives().containsKey(victim.id())) return;
		writer.happen(ABDUCTED, "target_hfid", victim.id(), "snatcher_hfid", troll.id(), "site_id", town);
	}

	private void turn(HistoricalFigure troll, HistoricalFigure captive, Site lair) {
		writer.happen(CHANGED, "changee_hfid", captive.id(), "changer_hfid", troll.id(), "old_race", captive.race(), "new_race", troll.race(), "new_race", nameOf(troll), "site_id", lair.id());
	}

	private String nameOf(HistoricalFigure troll) { return Names.race(troll); }

	private void breed(HistoricalFigure mother, Site lair, Random dice) {
		int father = mother.figureLinks().stream().filter(l -> l.type().equals("spouse")).map(HistoricalFigure.FigureLink::figureId).filter(id -> present.figure(id) != null && present.figure(id).isAlive()).findFirst().orElse(-1);
		appear(mother.race(), nameOf(mother), present.year(), lair, dice, "parent_hfid", mother.id(), OTHER_PARENT, father);
	}

	/** Gives its id, or -1 if this world has no names for beasts. */
	private int appear(String race, String kind, int born, Site lair, Random dice, Object... more) {
		String name = writer.beastName(dice).orElse(null);
		if (name == null) return -1;
		int id = present.nextFigure();
		writer.happen(FIGURE, Chronicler.and(new Object[] {"hfid", id, "name", name, "race", race, RACE_NAME, kind, "sex", dice.nextInt(2), "birth_year", born, "job", "standard",
			"site_id", lair.id(), "civ_id", -1}, more));
		return id;
	}

	/** Those who have grown up leave their parents, and worlds with few trolls get new ones. */
	private void settle(int now, Random dice) {
		for (HistoricalFigure troll : trolls()) {
			int home = present.homeOf(troll.id());
			if (troll.birthYear() <= 0 || Nightfolk.isYoung(troll, present.year()) || writer.shield().figures().contains(troll.id()) || parentsAt(troll, home).isEmpty()) continue;
			place(dice).ifPresent(lair -> writer.happen(MOVED, "hfid", troll.id(), "state", "settled", "reason", "lair", "site_id", lair.id()));
			return;
		}
		if (now >= wanted() || towns().isEmpty() || dice.nextDouble() >= strength.odds(now == 0 ? FIRST : NEXT)) return;
		List<Creature> kinds = Nightfolk.trollsOf(writer.history().world());
		Creature kind = kinds.isEmpty() ? null : kinds.get(dice.nextInt(kinds.size()));
		place(dice).ifPresent(lair -> {
			int id = appear(kind == null ? Nightfolk.TROLL : kind.id(), kind == null || kind.singular() == null ? "night troll" : kind.singular(), -1, lair, dice);
			if (id >= 0) writer.happen(MOVED, "hfid", id, "state", "settled", "reason", "lair", "site_id", lair.id());
		});
	}

	private List<Integer> parentsAt(HistoricalFigure child, int home) {
		return child.figureLinks().stream().filter(l -> l.type().equals("mother") || l.type().equals("father")).map(HistoricalFigure.FigureLink::figureId)
			.filter(id -> present.homeOf(id) == home).toList();
	}

	/** An empty lair within reach of a town if there is one, or else a ruin. */
	private Optional<Site> place(Random dice) {
		List<Site> towns = towns(), empty = writer.emptyPlaces();
		List<Site> near = empty.stream().filter(s -> towns.stream().anyMatch(t -> Ambitions.distance(s, t) <= REACH)).toList();
		return empty.size() <= SPARE || near.isEmpty() ? Optional.empty() : Optional.of(near.get(dice.nextInt(near.size())));
	}

	/** Somewhere below a tower, someone goes too far again. */
	private void experiment(Random dice) {
		long escaped = writer.loneBeasts().stream().filter(b -> Experiment.isMonster(b.race())).count();
		for (Map.Entry<Integer, HistoricalFigure> maker : Experiments.makersIn(writer.history()).entrySet()) {
			if (dice.nextDouble() >= strength.odds(MAKES) || !present.figure(maker.getValue().id()).isAlive()) continue;
			writer.happen(Experiments.MADE, "group_hfid", maker.getValue().id(), "site_id", maker.getKey());
			if (escaped >= MOST_ESCAPED || dice.nextDouble() >= ESCAPES) continue;
			Site tower = present.site(maker.getKey());
			List<Experiment> large = Experiments.kindsOf(writer.history().world(), maker.getValue().id()).stream().filter(k -> k.sort().isLarge()).toList();
			List<Site> lairs = writer.emptyPlaces().stream().filter(s -> Ambitions.distance(s, tower) <= REACH).toList();
			if (large.isEmpty() || lairs.isEmpty()) continue;
			Experiment kind = large.get(dice.nextInt(large.size()));
			Site lair = lairs.get(dice.nextInt(lairs.size()));
			int id = appear(kind.race(), kind.name(), present.year(), lair, dice);
			if (id >= 0) writer.happen(MOVED, "hfid", id, "state", "settled", "reason", "lair", "site_id", lair.id());
			escaped++;
		}
	}

	/** Has a troll settle near this town, for trying it out. Gives its id, or -1. */
	int settleNear(int town, Random dice) {
		Site near = present.site(town);
		if (near == null) return -1;
		Site lair = writer.emptyPlaces().stream().filter(s -> s.id() != town).min(Comparator.comparingInt((Site s) -> Ambitions.distance(s, near)).thenComparingInt(Site::id)).orElse(null);
		if (lair == null) return -1;
		List<Creature> kinds = Nightfolk.trollsOf(writer.history().world());
		Creature kind = kinds.isEmpty() ? null : kinds.get(dice.nextInt(kinds.size()));
		return appear(kind == null ? Nightfolk.TROLL : kind.id(), kind == null || kind.singular() == null ? "night troll" : kind.singular(), -1, lair, dice);
	}
}
