package io.github.gwmandrona.dfworlds.genesis;

import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.genesis.Annals.*;
import io.github.gwmandrona.dfworlds.genesis.Peoples.Nation;
import io.github.gwmandrona.dfworlds.living.Families;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.plot.Crime;
import io.github.gwmandrona.dfworlds.plot.Plan;
import io.github.gwmandrona.dfworlds.season.*;
import java.util.*;
import java.util.function.IntConsumer;
import java.util.stream.*;

/**
 * What the peoples lived through between their first towns and the present, told year by year. Realms spread, fight, break apart and
 * vanish. Those who matter have children who come after them, and what is lost lies where it was left.
 *
 * <p>This is faster and harsher than {@code living}, which protects towns because a player could be in one.
 */
final class Centuries {
	/** Living settlements that the land holds before nobody founds more. */
	private static final int CROWDED = 104;
	/** World tiles that an army and a beast will go. */
	private static final double MARCH = 13, PROWL = 9;
	/** Fewer settlements than this, and a kind of people would be close to its end. No player should find a world without elves. */
	private static final int REFUGE = 5;
	private static final int ADULT = 18, FEWEST_BEASTS = 12, MOST_CURSED = 3, MOST_TREASURES = 46;
	private static final List<String> GREAT = List.of("DWARF", "HUMAN", "ELF", "GOBLIN");
	private static final Map<String, Integer> SPREAD = Map.of("DWARF", 15, "HUMAN", 18, "ELF", 12, "GOBLIN", 14, "KOBOLD", 3);

	private record War(int id, Nation attackers, Nation defenders, int since) {
		boolean involves(Nation nation) { return attackers == nation || defenders == nation; }
	}

	/** Something that people write books about. @param kind as in {@link WrittenContent.Reference} */
	private record Matter(String kind, int id, String name, int year, Nation whose) {
	}

	private final Peoples peoples;
	private final Annals annals;
	private final Tongue tongue;
	private final Lands land;
	private final Random dice;
	private final List<Nation> nations;
	private final Map<Integer, Nation> holders = new HashMap<>();
	private final Map<Nation, List<Person>> heroes = new HashMap<>();
	/** Rulers and leaders whose children are told of. */
	private final Set<Person> lines = new LinkedHashSet<>();
	private final Map<Integer, List<Person>> dues = new HashMap<>();
	/** Everybody alive who has a home. */
	private final Set<Person> folk = new LinkedHashSet<>();
	private final List<War> wars = new ArrayList<>();
	/** Who took a town from whom, and has not been forgiven. */
	private final Map<Nation, Set<Nation>> wrongs = new HashMap<>();
	private final Map<Nation, Person> slayers = new HashMap<>();
	private final Map<Integer, Integer> ended = new HashMap<>();
	private final List<Person> vampires = new ArrayList<>(), beasts = new ArrayList<>(), weres = new ArrayList<>();
	private final List<Place> towers = new ArrayList<>();
	private final Set<Integer> secrets = new HashSet<>();
	/** Those who got away from a tower that fell. */
	private final List<Person> exiles = new ArrayList<>();
	private final List<Matter> matters = new ArrayList<>();
	private final Map<Integer, Map<String, Integer>> signs = new TreeMap<>();
	private int year, curses;

	Centuries(Peoples peoples) {
		this.peoples = peoples;
		annals = peoples.annals;
		tongue = peoples.tongue;
		land = peoples.land;
		dice = peoples.dice;
		nations = peoples.nations;
		peoples.beasts.stream().filter(b -> !b.places.isEmpty()).forEach(beasts::add);
	}

	// --- The course of a year --------------------------------------------------------------------------------------------

	void pass(IntConsumer passing) {
		annals.turn(year = 1);
		for (Nation nation : nations) {
			begin(nation);
			inherit(nation, null);
		}
		for (year = 2; year < peoples.years; year++) {
			passing.accept(year);
			annals.turn(year);
			List<Runnable> doings = new ArrayList<>();
			doings.add(() -> dues.getOrDefault(year, List.of()).stream().filter(Person::isAlive).forEach(p -> die(p, null, p.home, "old age")));
			for (Nation nation : nations) {
				doings.add(() -> spread(nation));
				doings.add(() -> work(nation));
				doings.add(() -> scheme(nation));
				doings.add(() -> quarrel(nation));
			}
			for (War war : wars) doings.add(() -> fight(war));
			for (Person beast : beasts) doings.add(() -> prowl(beast));
			for (Place tower : towers) doings.add(() -> darken(tower));
			doings.add(this::families);
			doings.add(this::plague);
			doings.add(this::curse);
			doings.add(this::learnSecrets);
			Collections.shuffle(doings, dice);
			doings.forEach(Runnable::run);
		}
		// Everything after this is told in no particular order.
		annals.turn(Integer.MIN_VALUE);
	}

	/** Every person of this place whom history knows, now that it is over. */
	List<Person> livingIn(Place home) { return folk.stream().filter(p -> p.home == home).toList(); }

	/** For how many years people lived there. */
	int lasted(Place ruin) { return ended.getOrDefault(ruin.id, peoples.years) - ruin.founded; }

	private boolean chance(double share) { return dice.nextDouble() < share; }
	private int between(int least, int most) { return peoples.between(least, most); }
	private <T> T pick(List<T> from) { return from.get(dice.nextInt(from.size())); }
	private static boolean ages(Person person) { return !person.race.equals("ELF") && !person.race.equals("GOBLIN"); }
	private boolean isGrown(Person person) { return person.birth + ADULT <= year; }
	private Nation nationOf(Place place) { return holders.get(place.id); }
	private void sign(String what, int weight) { signs.computeIfAbsent(year, k -> new TreeMap<>()).merge(what, weight, Integer::sum); }
	private void remember(String kind, int id, String name, Nation whose) { matters.add(new Matter(kind, id, name, year, whose)); }
	private List<Place> homes() { return nations.stream().flatMap(n -> n.homes.stream()).toList(); }
	private double distance(Place a, Place b) { return land.distance(a.tile, b.tile); }

	/** True if no more of a people's settlements may be lost. */
	private boolean isLast(Nation nation) { return GREAT.contains(nation.race) && nations.stream().filter(n -> n.race.equals(nation.race)).mapToInt(n -> n.homes.size()).sum() <= REFUGE; }

	private static int room(Place place) {
		return switch (place.type) {
			case "town" -> 900;
			case "dark fortress" -> 800;
			case "fortress" -> 420;
			case "mountain halls" -> 260;
			case "forest retreat", "dark pits" -> 200;
			case "cave" -> 60;
			default -> 130;
		};
	}

	// --- People ----------------------------------------------------------------------------------------------------------

	private Person settler(Nation nation, Place home, int age) {
		Person person = peoples.born(nation, year - age);
		live(person, home);
		return person;
	}

	private void live(Person person, Place home) {
		person.home = home;
		folk.add(person);
		if (person.last != Integer.MAX_VALUE || !ages(person)) return;
		person.last = person.birth + (person.race.equals("DWARF") ? between(150, 169) : between(56, 90));
		dues.computeIfAbsent(Math.max(year + 1, person.last), k -> new ArrayList<>()).add(person);
	}

	private void move(Person person, Place to, String reason) {
		person.home = to;
		annals.note(year, "change hf state", "hfid", person.id, "state", "settled", "reason", reason, "site_id", to.id, "subregion_id", -1, "feature_layer_id", -1, "coords", to.at.x() + "," + to.at.y());
	}

	private void parent(Person parent, Person child) {
		annals.link(parent, "child", child, 100);
		annals.link(child, parent.sex == HistoricalFigure.MALE ? "father" : "mother", parent, 100);
	}

	private List<Person> kin(Person person, String tie) { return person.kin.stream().filter(k -> k.type().equals(tie)).map(k -> annals.people.get(k.figureId())).toList(); }

	private List<Person> children(Person person) { return kin(person, "child"); }

	private Person spouse(Person person) { return kin(person, "spouse").stream().filter(Person::isAlive).findFirst().orElse(null); }

	private void marry(Nation nation, Person one) {
		Person other = settler(nation, one.home, Math.max(ADULT, year - one.birth + between(-4, 4)));
		other.sex = 1 - one.sex;
		other.caste = other.sex == HistoricalFigure.MALE ? "MALE" : "FEMALE";
		annals.link(one, "spouse", other, 100);
		annals.link(other, "spouse", one, 100);
	}

	/** Those who lead have children, and some of those do something with their lives. */
	private void families() {
		for (Person one : List.copyOf(lines)) {
			if (!one.isAlive()) {
				lines.remove(one);
				continue;
			}
			Nation nation = one.home == null ? null : nationOf(one.home);
			if (nation == null || !isGrown(one) || one.race.startsWith("DEMON")) continue;
			Person other = spouse(one);
			int age = year - one.birth;
			if (other == null) {
				if (age < 45 && kin(one, "spouse").isEmpty() && chance(0.12)) marry(nation, one);
				continue;
			}
			int eldest = Math.max(age, year - other.birth), youngest = Math.min(age, year - other.birth);
			if (youngest < 19 || eldest > (one.race.equals("DWARF") ? 100 : 43) && ages(one) || children(one).size() >= 3 || !chance(ages(one) && !one.race.equals("DWARF") ? 0.14 : 0.04)) continue;
			Person child = peoples.born(nation, year);
			// Someone from elsewhere can lead here too.
			child.race = one.race;
			live(child, one.home);
			parent(one, child);
			parent(other, child);
			if (nation.ruler == one) annals.note(year, "heir born", "civ_id", nation.group.id, "hfid", child.id, "ruler_hfid", one.id);
		}
		for (Nation nation : nations) {
			if (nation.ruler == null) continue;
			for (Person child : children(nation.ruler)) if (child.isAlive() && year - child.birth == 20 && chance(0.4)) heroes(nation).add(child);
		}
	}

	private List<Person> heroes(Nation nation) { return heroes.computeIfAbsent(nation, k -> new ArrayList<>()); }

	/** Somebody who can lead an army or kill a beast. */
	private Person champion(Nation nation) {
		List<Person> all = heroes(nation);
		all.removeIf(p -> !p.isAlive() || p.home == null || nationOf(p.home) != nation);
		List<Person> able = all.stream().filter(p -> ages(p) && !p.race.equals("DWARF") ? year - p.birth < 55 : true).toList();
		if (able.size() < 2 + nation.homes.size() / 4 && (able.isEmpty() || chance(0.4))) {
			Person hero = settler(nation, pick(nation.homes), between(20, 34));
			List<Peoples.Trade> arms = Peoples.TRADES.get(nation.race).stream().filter(t -> List.of("SWORD", "AXE", "HAMMER", "SPEAR", "MACE", "BOW", "SNEAK").contains(t.skill())).toList();
			Peoples.Trade trade = pick(arms);
			hero.job = trade.job();
			hero.skills.add(new HistoricalFigure.Skill(trade.skill(), 100 * between(60, 190)));
			all.add(hero);
			return hero;
		}
		return pick(able);
	}

	/** Somebody dies in this place: someone history knows, or someone whom it only names because of this. */
	private Person victim(Nation nation, Place place) {
		List<Person> known = place == null ? heroes(nation).stream().filter(p -> p.isAlive() && isGrown(p)).toList() : folk.stream().filter(p -> p.home == place && isGrown(p) && !p.fields.contains(Curses.INTERACTION)).toList();
		if (!known.isEmpty() && chance(place == null ? 0.35 : 0.4)) return pick(known);
		Person person = settler(nation, place != null ? place : pick(nation.homes), between(19, 48));
		person.job = pick(Peoples.TRADES.get(nation.race)).job();
		Person elder = place == null ? null : place.leader;
		if (elder != null && person.birth - elder.birth >= 19 && person.birth - elder.birth <= 45 && children(elder).size() < 5 && elder.race.equals(person.race) && chance(0.5)) parent(elder, person);
		return person;
	}

	/** @param more fields for the event @return the event */
	private int die(Person dead, Person killer, Place where, String cause, Object... more) {
		int weapon = killer == null ? -1 : killer.holds.stream().filter(a -> annals.treasures.get(a).itemType().equals("weapon")).findFirst().orElse(-1);
		int event = annals.die(dead, killer, where, year, cause, weapon, more);
		Place home = dead.home;
		Nation nation = home == null ? null : nationOf(home);
		folk.remove(dead);
		if (nation != null) {
			annals.join(dead, nation.group, true);
			annals.join(dead, home.council, true);
			dead.home = null;
			List<Integer> goods = List.copyOf(dead.holds);
			for (int treasure : goods) {
				annals.give(treasure, nation.capital(), null);
				annals.note(year, "artifact stored", "artifact_id", treasure, "unit_id", -1, "hist_figure_id", dead.id, "site_id", nation.capital().id);
			}
			if (killer != null && killer.isAlive()) resent(dead, killer);
			if (nation.ruler == dead) {
				if (killer != null) slayers.put(nation, killer);
				inherit(nation, dead);
			} else if (home.leader == dead) {
				lead(nation, home, dead);
			}
		}
		return event;
	}

	/** Children do not forgive whoever killed a parent. */
	private void resent(Person dead, Person killer) {
		for (Person child : children(dead)) {
			if (!child.isAlive() || year - child.birth < 6 || child == killer || !chance(0.6)) continue;
			child.feelings.add(new HistoricalFigure.Relationship(Families.FEUD_TIE, killer.id));
			annals.note(year, "grudge inherited", "hfid", child.id, "target_hfid", killer.id, "teacher_hfid", dead.id, "slain", true);
			return;
		}
	}

	private Person heirOf(Person dead, Place home) {
		if (dead == null) return null;
		List<Person> near = new ArrayList<>(children(dead));
		for (Person parent : Stream.concat(kin(dead, "father").stream(), kin(dead, "mother").stream()).toList()) children(parent).stream().filter(c -> !near.contains(c)).forEach(near::add);
		return near.stream().filter(p -> p.isAlive() && p.home != null && isGrown(p) && nationOf(p.home) == nationOf(home) && (nationOf(p.home).ruler != p) && (p.home.leader != p || p.home == home) && !p.fields.contains(Curses.INTERACTION)).findFirst().orElse(null);
	}

	/** Somebody has to rule. */
	private void inherit(Nation nation, Person dead) {
		if (nation.homes.isEmpty()) return;
		Place seat = nation.capital();
		if (dead != null) nation.buried.add(dead);
		Person heir = heirOf(dead, seat);
		boolean related = heir != null;
		if (heir == null && dead == null && nation.race.equals("GOBLIN") && peoples.beasts.stream().noneMatch(b -> b.race.equals("DEMON_1"))) {
			heir = annals.being(tongue.beast(), "DEMON_1", "torture", "darkness", "lies");
			heir.home = seat;
			folk.add(heir);
			peoples.beasts.add(heir);
		}
		if (heir == null) heir = heroes(nation).stream().filter(p -> p.isAlive() && isGrown(p) && p.home != null && nationOf(p.home) == nation && p.home.leader != p).findFirst().orElse(null);
		if (heir == null) heir = settler(nation, seat, between(22, 40));
		if (heir.home != seat) move(heir, seat, "none");
		crown(nation, heir, related ? new Object[] {"heir_of_hfid", dead.id} : new Object[0]);
	}

	private void crown(Nation nation, Person ruler, Object... more) {
		String[] title = Peoples.RULERS.get(nation.race);
		nation.ruler = ruler;
		lines.add(ruler);
		annals.appoint(ruler, nation.group, title[0], title[1], year, more);
		remember("HISTORICAL_FIGURE", ruler.id, ruler.name, nation);
	}

	private void lead(Nation nation, Place home, Person dead) {
		Person heir = heirOf(dead, home);
		boolean related = heir != null;
		if (heir == null) heir = folk.stream().filter(p -> p.home == home && isGrown(p) && p != nation.ruler && !p.fields.contains(Curses.INTERACTION) && year - p.birth < 50).findFirst().orElse(null);
		if (heir == null) heir = settler(nation, home, between(22, 40));
		if (heir.home != home) move(heir, home, "none");
		String title = Peoples.LEADERS.get(nation.race);
		home.leader = heir;
		lines.add(heir);
		annals.appoint(heir, home.council, title, title, year, related ? new Object[] {"heir_of_hfid", dead.id} : new Object[0]);
	}

	// --- Realms ----------------------------------------------------------------------------------------------------------

	private void begin(Nation nation) {
		for (Place home : nation.homes) {
			holders.put(home.id, nation);
			home.folk = room(home) / 5;
			lead(nation, home, null);
		}
	}

	private void spread(Nation nation) {
		if (nation.homes.isEmpty()) return;
		int crowd = 0;
		for (Place home : nation.homes) {
			int room = room(home);
			home.folk = Math.min(room, home.folk + 1 + (int) (home.folk * 0.05 * (1 - (double) home.folk / room)));
			if (home.folk > room * 0.6) crowd++;
		}
		if (nation.homes.size() >= 9 && chance(0.007)) {
			breakApart(nation);
			return;
		}
		if (!nation.ruins.isEmpty() && chance(0.012)) {
			reclaim(nation, pick(nation.ruins));
			return;
		}
		boolean planned = !nation.plans.isEmpty() && chance(0.2);
		if (!planned && (nation.homes.size() >= SPREAD.get(nation.race) || homes().size() >= CROWDED || !chance(Math.min(0.16, 0.022 * crowd)))) return;
		String type = planned ? nation.plans.pop() : switch (nation.race) {
			case "DWARF" -> pick(List.of("hillocks", "hillocks", "hillocks", "mountain halls", "fortress"));
			case "HUMAN" -> pick(List.of("hamlet", "hamlet", "hamlet", "hamlet", "town"));
			case "ELF" -> "forest retreat";
			case "GOBLIN" -> pick(List.of("dark pits", "dark pits", "dark pits", "dark pits", "dark fortress"));
			default -> "cave";
		};
		int tile = peoples.next(nation, type);
		if (tile < 0) return;
		Place from = nation.homes.stream().min(Comparator.comparingDouble((Place h) -> land.distance(h.tile, tile)).thenComparingInt(h -> h.id)).orElseThrow();
		Place place = peoples.found(nation, type, tile, year);
		nation.homes.add(place);
		holders.put(place.id, nation);
		place.folk = 20;
		from.folk = Math.max(10, from.folk - 20);
		lead(nation, place, null);
		remember("SITE", place.id, place.name, nation);
		sign("growth", 1);
		if (Peoples.isLarge(place)) holiday(nation, annals.lastNote(), 0.15);
	}

	private void reclaim(Nation nation, Place ruin) {
		if (nation.homes.stream().noneMatch(h -> distance(h, ruin) < 9)) return;
		nation.ruins.remove(ruin);
		seat(nation, ruin);
		annals.note(year, "reclaim site", "civ_id", nation.group.id, "site_civ_id", ruin.council.id, "site_id", ruin.id);
		ruin.folk = 25;
		lead(nation, ruin, null);
		sign("growth", 2);
		remember("SITE", ruin.id, ruin.name, nation);
	}

	/** Gives a place new masters. */
	private void seat(Nation nation, Place place) {
		place.council = annals.group(tongue.council(), nation.race, "sitegovernment", nation.group);
		place.owner = place.council.id;
		place.leader = null;
		nation.homes.add(place);
		holders.put(place.id, nation);
	}

	/** The far half of a realm goes its own way. */
	private void breakApart(Nation nation) {
		List<Place> far = nation.homes.stream().filter(h -> h != nation.capital()).sorted(Comparator.comparingDouble((Place h) -> -distance(h, nation.capital())).thenComparingInt(h -> h.id)).limit(nation.homes.size() / 2).toList();
		Place seat = far.stream().filter(Peoples::isLarge).findFirst().orElse(far.getFirst());
		Person rebel = seat.leader;
		Nation young = new Nation(nation.race, annals.group(tongue.nation(), nation.race, "civilization", null), nation.speech);
		nations.add(young);
		young.gods.addAll(nation.gods);
		young.group.worship.addAll(nation.group.worship);
		int event = annals.note(year, "insurrection started", "target_civ_id", nation.group.id, "site_id", seat.id, "outcome", "population gone");
		annals.note(year, "entity created", "entity_id", young.group.id, "site_id", seat.id, "structure_id", -1);
		nation.homes.removeAll(far);
		young.homes.add(seat);
		far.stream().filter(h -> h != seat).forEach(young.homes::add);
		for (Place home : young.homes) {
			annals.join(home.council, young.group);
			holders.put(home.id, young);
		}
		if (rebel != null && rebel.isAlive() && rebel != nation.ruler) {
			seat.leader = null;
			crown(young, rebel);
			lead(young, seat, null);
		} else {
			inherit(young, null);
		}
		// A ruler who lived among the rebels is a stranger there now.
		if (nation.ruler.home != nation.capital()) move(nation.ruler, nation.capital(), "flight");
		holiday(young, event, 1);
		sign("strife", 6);
		remember("ENTITY", young.group.id, young.group.name, young);
		if (chance(0.7)) declare(nation, young, "CONQUER", seat.id);
	}

	/** People leave a place that is no more. */
	private void empty(Place place, double saved) {
		Nation nation = nationOf(place);
		nation.homes.remove(place);
		holders.remove(place.id);
		place.owner = -1;
		place.folk = 0;
		place.leader = null;
		ended.put(place.id, year);
		nation.ruins.add(place);
		scatter(nation, place, saved);
		// So that those who dig there find more than huts.
		if (place.buildings.stream().noneMatch(b -> b.type().equals("library")) && Peoples.isLarge(place)) {
			peoples.add(nation, place, nation.race.equals("GOBLIN") ? "dark tower" : nation.race.equals("DWARF") ? "mead hall" : "keep", null, null, List.of());
			if (!nation.race.equals("GOBLIN") && chance(0.6)) peoples.add(nation, place, "library", null, null, List.of());
		}
	}

	/** @param saved what share of them gets away */
	private void scatter(Nation nation, Place place, double saved) {
		List<Person> there = folk.stream().filter(p -> p.home == place).toList();
		Place refuge = nation.homes.stream().min(Comparator.comparingDouble((Place h) -> distance(h, place)).thenComparingInt(h -> h.id)).orElse(null);
		if (refuge == null) refuge = nations.stream().filter(n -> n != nation && n.race.equals(nation.race)).flatMap(n -> n.homes.stream()).min(Comparator.comparingDouble((Place h) -> distance(h, place)).thenComparingInt(h -> h.id)).orElse(null);
		boolean over = nation.homes.isEmpty();
		if (over) {
			annals.note(year, "entity dissolved", "entity_id", nation.group.id, "reason", "heavy losses in battle");
			remember("ENTITY", nation.group.id, nation.group.name, nation);
			sign("fall", 12);
			for (War war : List.copyOf(wars)) if (war.involves(nation)) end(war, false);
		}
		for (Person person : there) {
			// Nobody inherits what is gone.
			boolean ruler = nation.ruler == person;
			if (over && ruler) {
				nation.buried.add(person);
				nation.ruler = null;
			}
			if (refuge != null && (chance(saved) || ruler && !over)) move(person, refuge, "flight");
			else quietly(person, place);
		}
		if (!over && nation.ruler != null && nation.ruler.home != nation.capital()) move(nation.ruler, nation.capital(), "flight");
	}

	/** Somebody dies in the ruins of a home, and nobody comes after them there. */
	private void quietly(Person person, Place place) {
		annals.join(person, place.council, true);
		person.home = null;
		folk.remove(person);
		annals.die(person, null, place, year, chance(0.5) ? "struck" : "burned", -1);
		for (int treasure : List.copyOf(person.holds)) {
			annals.give(treasure, place, null);
			annals.note(year, "artifact lost", "artifact_id", treasure, "site_id", place.id);
		}
	}

	// --- War -------------------------------------------------------------------------------------------------------------

	private double reach(Nation one, Nation other) {
		double least = 99;
		for (Place a : one.homes) for (Place b : other.homes) least = Math.min(least, distance(a, b));
		return least;
	}

	private static double zeal(String race) { return switch (race) { case "GOBLIN" -> 0.05; case "HUMAN" -> 0.012; case "DWARF" -> 0.007; case "ELF" -> 0.006; default -> 0; }; }

	private void quarrel(Nation nation) {
		if (nation.homes.isEmpty() || wars.stream().filter(w -> w.involves(nation)).count() >= 2 || !chance(zeal(nation.race) * 1.8)) return;
		Set<Nation> hated = wrongs.getOrDefault(nation, Set.of());
		Person slayer = slayers.get(nation);
		List<Nation> near = nations.stream().filter(n -> n != nation && !n.homes.isEmpty() && !n.race.equals("KOBOLD") && wars.stream().noneMatch(w -> w.involves(n) && w.involves(nation)) && reach(nation, n) <= MARCH).toList();
		if (near.isEmpty()) return;
		Nation enemy = near.stream().filter(n -> slayer != null && slayer.isAlive() && slayer.home != null && nationOf(slayer.home) == n).findFirst().orElse(null);
		if (enemy != null) {
			slayers.remove(nation);
			declare(nation, enemy, "AVENGE", slayer.id);
			return;
		}
		enemy = near.stream().filter(hated::contains).findFirst().orElse(null);
		if (enemy != null) {
			hated.remove(enemy);
			declare(nation, enemy, "PUNISH", -1);
			return;
		}
		// Their own kind only if there is nobody else.
		enemy = pick(near);
		if (enemy.race.equals(nation.race) && chance(0.5)) return;
		Nation other = enemy;
		Place wanted = other.homes.stream().min(Comparator.comparingDouble((Place h) -> nation.homes.stream().mapToDouble(o -> distance(o, h)).min().orElse(0)).thenComparingInt(h -> h.id)).orElseThrow();
		declare(nation, enemy, "CONQUER", wanted.id);
	}

	private void declare(Nation attackers, Nation defenders, String reason, int target) {
		String name = tongue.war();
		int war = annals.affair("war", name, year, -1, attackers.group.id, defenders.group.id, -1, -1, List.of(), "aggressor_ent_id", attackers.group.id, "defender_ent_id", defenders.group.id);
		annals.add(war, annals.note(year, "war declared", "name", name, "aggressor_ent_id", attackers.group.id, "defender_ent_id", defenders.group.id, "site_id", defenders.capital().id, "reason", reason, "target", target));
		wars.add(new War(war, attackers, defenders, year));
		sign("war", 3);
	}

	private void end(War war, boolean peace) {
		if (!wars.remove(war)) return;
		annals.end(war.id, year);
		if (peace) annals.add(war.id, annals.note(year, "peace accepted", "topic", "peace", "source", war.defenders.group.id, "destination", war.attackers.group.id, "site_id", -1));
	}

	private void fight(War war) {
		if (!wars.contains(war)) return;
		if (war.attackers.homes.isEmpty() || war.defenders.homes.isEmpty()) {
			end(war, false);
			return;
		}
		if (year - war.since > 3 && chance(0.06 + 0.012 * (year - war.since))) {
			end(war, true);
			return;
		}
		if (!chance(0.42)) return;
		boolean first = chance(0.66);
		Nation ours = first ? war.attackers : war.defenders, theirs = first ? war.defenders : war.attackers;
		List<Place> near = theirs.homes.stream().filter(h -> ours.homes.stream().anyMatch(o -> distance(o, h) <= MARCH))
			.sorted(Comparator.comparingDouble((Place h) -> ours.homes.stream().mapToDouble(o -> distance(o, h)).min().orElse(0)).thenComparingInt(h -> h.id)).limit(4).toList();
		if (near.isEmpty()) return;
		battle(war, ours, theirs, pick(near));
	}

	private static double might(String race) { return switch (race) { case "GOBLIN" -> 1.25; case "DWARF" -> 1.2; case "HUMAN" -> 1; default -> 0.9; }; }

	private int strength(Nation nation) { return nation.homes.stream().mapToInt(h -> h.folk).sum(); }

	private void battle(War war, Nation ours, Nation theirs, Place target) {
		Place from = ours.homes.stream().min(Comparator.comparingDouble((Place h) -> distance(h, target)).thenComparingInt(h -> h.id)).orElseThrow();
		boolean field = chance(0.22) && distance(from, target) >= 3;
		int army = Math.max(25, strength(ours) / 6), guard = Math.max(12, field ? strength(theirs) / 8 : target.folk / 3 + strength(theirs) / 14);
		double attack = army * might(ours.race) * (0.4 + dice.nextDouble()), defence = guard * might(theirs.race) * (0.6 + dice.nextDouble()) * (Set.of("fortress", "dark fortress").contains(target.type) && !field ? 1.4 : 1);
		boolean won = attack > defence;
		int lost = (int) (army * (won ? 0.05 + 0.15 * dice.nextDouble() : 0.2 + 0.3 * dice.nextDouble())), fallen = (int) (guard * (won ? 0.2 + 0.4 * dice.nextDouble() : 0.05 + 0.2 * dice.nextDouble()));
		Person general = champion(ours), captain = champion(theirs);
		List<Integer> events = new ArrayList<>();
		Coord at = target.at;
		if (field) {
			at = new Coord((from.at.x() + target.at.x()) / 2, (from.at.y() + target.at.y()) / 2);
			events.add(annals.note(year, "field battle", "attacker_civ_id", ours.group.id, "defender_civ_id", theirs.group.id, "site_id", target.id, "attacker_general_hfid", general.id, "defender_general_hfid", captain.id, "won", won, "coords", at.x() + "," + at.y()));
		} else {
			events.add(annals.note(year, "attacked site", "attacker_civ_id", ours.group.id, "defender_civ_id", theirs.group.id, "site_civ_id", target.council.id, "site_id", target.id, "attacker_general_hfid", general.id, "defender_general_hfid", captain.id));
		}
		int fight = events.getFirst();
		List<Person> bodies = new ArrayList<>(), attackers = new ArrayList<>(List.of(general)), defenders = new ArrayList<>(List.of(captain));
		for (int i = between(1, 4) + (won && !field ? 1 : 0); i > 0; i--) {
			boolean defender = chance(won ? 0.75 : 0.4);
			Person victim = defender ? victim(theirs, field ? null : target) : victim(ours, null), killer = defender ? general : captain;
			if (victim == killer || !victim.isAlive() || !killer.isAlive()) continue;
			(defender ? defenders : attackers).add(victim);
			bodies.add(victim);
			events.add(die(victim, killer, field ? null : target, "struck"));
		}
		if (general.isAlive() && captain.isAlive() && chance(0.22)) {
			Person winner = won ? general : captain, loser = won ? captain : general;
			bodies.add(loser);
			events.add(die(loser, winner, field ? null : target, "struck"));
			remember("HISTORICAL_FIGURE", winner.id, winner.name, won ? ours : theirs);
		}
		String name = tongue.battle();
		List<Object> facts = new ArrayList<>(List.of("war_eventcol", war.id, "attacking_squad_race", ours.race, "attacking_squad_site", from.id, "attacking_squad_number", army, "attacking_squad_deaths", lost,
			"defending_squad_race", theirs.race, "defending_squad_number", guard, "defending_squad_deaths", fallen, "outcome", won ? "attacker won" : "defender won", "coords", at.x() + "," + at.y()));
		attackers.stream().distinct().forEach(p -> facts.addAll(List.of("attacking_hfid", p.id)));
		defenders.stream().distinct().forEach(p -> facts.addAll(List.of("defending_hfid", p.id)));
		annals.affair("battle", name, year, year, ours.group.id, theirs.group.id, field ? -1 : target.id, war.id, events, facts.toArray());
		from.folk = Math.max(8, from.folk - lost);
		sign("war", 2);
		remember(Annals.NOTE, fight, name, won ? ours : theirs);
		// Those who died may have been the last who lived there under this rule.
		if (field || nationOf(target) != theirs) return;
		target.folk = Math.max(5, target.folk - fallen);
		if (won) conquer(war, ours, theirs, target, general, bodies);
		else if (Peoples.isLarge(target)) holiday(theirs, fight, 0.12);
	}

	private void conquer(War war, Nation ours, Nation theirs, Place target, Person general, List<Person> bodies) {
		double fate = dice.nextDouble();
		boolean safe = isLast(theirs) && !ours.race.equals(theirs.race), wild = ours.race.equals("GOBLIN") || theirs.race.equals("GOBLIN") || Peoples.isLarge(target) == chance(0.25);
		List<Integer> spoils = annals.treasures.stream().filter(a -> a.siteId() == target.id && !secrets.contains(a.id())).map(Artifact::id).toList();
		wrongs.computeIfAbsent(theirs, k -> new LinkedHashSet<>()).add(ours);
		List<Integer> events = new ArrayList<>();
		if (safe || fate < 0.34) {
			events.add(annals.note(year, "plundered site", "attacker_civ_id", ours.group.id, "defender_civ_id", theirs.group.id, "site_civ_id", target.council.id, "site_id", target.id));
			target.folk = Math.max(5, target.folk * 2 / 3);
			if (!spoils.isEmpty() && chance(0.5)) carryOff(pick(spoils), general, ours.capital());
			if (ours.race.equals("GOBLIN") && chance(0.6)) abduct(ours, theirs, target, general);
		} else if (fate < (wild ? 0.64 : 0.86)) {
			boolean betrayed = chance(0.12) && target.leader != null;
			List<Person> grown = betrayed ? folk.stream().filter(p -> p.home == target && isGrown(p) && p != target.leader && p != theirs.ruler).toList() : List.of();
			Group before = target.council;
			theirs.homes.remove(target);
			target.council = null;
			boolean seatLost = theirs.homes.isEmpty();
			scatterFrom(theirs, target, seatLost, before);
			seat(ours, target);
			List<Object> facts = new ArrayList<>(List.of("attacker_civ_id", ours.group.id, "new_site_civ_id", target.council.id, "defender_civ_id", theirs.group.id, "site_civ_id", before.id, "site_id", target.id));
			grown.stream().filter(Person::isAlive).findFirst().ifPresent(p -> facts.addAll(List.of("traitor_hfid", p.id)));
			events.add(annals.note(year, "site taken over", facts.toArray()));
			Person governor = general.isAlive() && ours.ruler != general && general.home.leader != general && chance(0.6) ? general : settler(ours, target, between(24, 44));
			if (governor.home != target) move(governor, target, "conquest");
			String title = Peoples.LEADERS.get(ours.race);
			target.leader = governor;
			lines.add(governor);
			annals.appoint(governor, target.council, title, title, year);
			events.add(annals.note(year, "new site leader", "attacker_civ_id", ours.group.id, "new_site_civ_id", target.council.id, "defender_civ_id", theirs.group.id, "site_civ_id", before.id, "site_id", target.id, "new_leader_hfid", governor.id));
			holiday(ours, events.getFirst(), Peoples.isLarge(target) ? 0.3 : 0.05);
			sign("conquest " + ours.race, 2);
		} else {
			events.add(annals.note(year, "destroyed site", "attacker_civ_id", ours.group.id, "defender_civ_id", theirs.group.id, "site_civ_id", target.council.id, "site_id", target.id));
			for (int treasure : spoils) {
				if (chance(0.4)) carryOff(treasure, general, ours.capital());
				else annals.note(year, "artifact lost", "artifact_id", treasure, "site_id", target.id);
			}
			remember("SITE", target.id, target.name, theirs);
			empty(target, 0.5);
			holiday(theirs, events.getFirst(), Peoples.isLarge(target) ? 0.4 : 0.1);
			sign("ruin", 3);
		}
		if (ours.race.equals("GOBLIN") && !bodies.isEmpty() && chance(0.4)) {
			List<Object> facts = new ArrayList<>(List.of("site_id", target.id, "victim_entity", theirs.group.id, "civ", ours.group.id, "abuse_type", pick(List.of("impaled", "piled", "hung", "mutilated"))));
			bodies.forEach(b -> facts.addAll(List.of("bodies", b.id)));
			events.add(annals.note(year, "body abused", facts.toArray()));
		}
		annals.affair("site conquered", "", year, year, ours.group.id, theirs.group.id, target.id, war.id, events, "war_eventcol", war.id, "ordinal", 1, "attacking_enid", ours.group.id, "defending_enid", theirs.group.id);
	}

	/** Those who lived in a town that was taken flee, or stay and bow to the new masters. */
	private void scatterFrom(Nation theirs, Place target, boolean over, Group before) {
		holders.remove(target.id);
		target.leader = null;
		List<Person> staying = over ? List.of() : folk.stream().filter(p -> p.home == target && p != theirs.ruler && chance(0.4)).toList();
		target.council = before;
		staying.forEach(p -> p.home = null);
		scatter(theirs, target, 0.75);
		staying.forEach(p -> p.home = target);
	}

	private void carryOff(int treasure, Person by, Place to) {
		annals.give(treasure, to, null);
		annals.note(year, "artifact stored", "artifact_id", treasure, "unit_id", -1, "hist_figure_id", by.id, "site_id", to.id);
	}

	private void abduct(Nation goblins, Nation from, Place place, Person snatcher) {
		Person child = settler(from, place, between(3, 11));
		if (place.leader != null && child.birth - place.leader.birth >= 19 && (child.birth - place.leader.birth <= 45 || !ages(child)) && place.leader.race.equals(child.race)) parent(place.leader, child);
		annals.note(year, "hf abducted", "target_hfid", child.id, "snatcher_hfid", snatcher.id, "site_id", place.id, "subregion_id", -1, "feature_layer_id", -1);
		move(child, pick(goblins.homes), "none");
	}

	// --- Beasts ----------------------------------------------------------------------------------------------------------

	private void prowl(Person beast) {
		if (!beast.isAlive() || beast.places.isEmpty() || !chance(beast.race.startsWith("TITAN") ? 0.006 : 0.03)) return;
		Place lair = annals.places.get(beast.places.getFirst().siteId() - 1);
		List<Place> near = nations.stream().filter(n -> !n.race.equals("GOBLIN") && !n.race.equals("KOBOLD")).flatMap(n -> n.homes.stream()).filter(h -> distance(h, lair) <= PROWL).toList();
		if (near.isEmpty()) return;
		Place target = pick(near);
		Nation nation = nationOf(target);
		boolean dragon = beast.race.equals("DRAGON");
		String cause = dragon ? "burned in dragon fire" : "struck";
		List<Integer> events = new ArrayList<>(List.of(annals.note(year, "hf attacked site", "attacker_hfid", beast.id, "defender_civ_id", nation.group.id, "site_civ_id", target.council.id, "site_id", target.id)));
		for (int dead = between(1, 2); dead > 0; dead--) {
			Person victim = victim(nation, target);
			if (victim.isAlive()) events.add(die(victim, beast, target, cause));
		}
		sign("beast " + beast.id, 2);
		remember("HISTORICAL_FIGURE", beast.id, beast.name, nation);
		boolean razed = !isLast(nation) && nationOf(target) == nation && chance(dragon ? 0.3 : 0.12) && target.folk < 260;
		if (razed) {
			events.add(annals.note(year, "hf destroyed site", "attacker_hfid", beast.id, "defender_civ_id", nation.group.id, "site_civ_id", target.council.id, "site_id", target.id));
			for (Artifact treasure : List.copyOf(annals.treasures)) {
				if (treasure.siteId() != target.id || secrets.contains(treasure.id())) continue;
				if (dragon) {
					annals.give(treasure.id(), lair, null);
					annals.note(year, "artifact possessed", "artifact_id", treasure.id(), "unit_id", -1, "hist_figure_id", beast.id, "site_id", lair.id);
				} else {
					annals.note(year, "artifact lost", "artifact_id", treasure.id(), "site_id", target.id);
				}
			}
			remember("SITE", target.id, target.name, nation);
			empty(target, 0.6);
			holiday(nation, events.getLast(), 0.25);
			sign("beast " + beast.id, 5);
		} else if (chance(dragon ? 0.14 : 0.24) && beasts.stream().filter(Person::isAlive).count() > FEWEST_BEASTS && !nation.homes.isEmpty()) {
			Person hero = champion(nation);
			if (hero.isAlive()) {
				int event = annals.die(beast, hero, target, year, "struck", hero.holds.stream().findFirst().orElse(-1));
				events.add(event);
				lair.people.remove(beast);
				remember("HISTORICAL_FIGURE", hero.id, hero.name, nation);
				remember(Annals.NOTE, event, "the death of " + beast.name, nation);
				holiday(nation, event, 0.8);
				sign("hero", 4);
			}
		} else {
			target.folk = Math.max(5, target.folk - between(3, 15));
		}
		annals.affair("beast attack", "", year, year, -1, nation.group.id, target.id, -1, events, "defending_enid", nation.group.id, "ordinal", 1, "attacker_hfid", beast.id);
	}

	/** Sickness goes from town to town. */
	private void plague() {
		List<Place> all = homes().stream().filter(h -> h.folk > 90).toList();
		if (all.isEmpty() || !chance(0.011)) return;
		Place source = pick(all);
		List<Place> struck = all.stream().sorted(Comparator.comparingDouble((Place h) -> distance(h, source)).thenComparingInt(h -> h.id)).limit(between(2, 6)).toList();
		for (Place place : struck) {
			Nation nation = nationOf(place);
			for (int i = between(1, 3); i > 0; i--) {
				Person victim = victim(nation, place);
				if (victim.isAlive() && nationOf(place) == nation) die(victim, null, place, "infection");
			}
			place.folk /= 2;
			if (!Peoples.isLarge(place) && !isLast(nation) && nation.homes.size() > 1 && chance(0.3)) {
				annals.note(year, "site died", "civ_id", nation.group.id, "site_civ_id", place.council.id, "site_id", place.id);
				remember("SITE", place.id, place.name, nation);
				empty(place, 0.8);
			}
		}
		sign("plague", 9);
	}

	// --- Those who will not die ------------------------------------------------------------------------------------------

	/** Whoever defiles a temple answers to its god. */
	private void curse() {
		vampires.removeIf(v -> !v.isAlive());
		weres.removeIf(v -> !v.isAlive());
		for (Person vampire : List.copyOf(vampires)) {
			if (vampire.home == null) continue;
			Nation nation = nationOf(vampire.home);
			if (chance(0.045)) {
				Person victim = victim(nation, vampire.home);
				if (victim != vampire && victim.isAlive()) die(victim, chance(0.5) ? vampire : null, vampire.home, "drained");
			}
			if (vampire.home != null && chance(0.03)) {
				Place next = pick(nation.homes);
				annals.note(year, "hf confronted", "hfid", vampire.id, "situation", "general suspicion", "reason", "ageless", "site_id", vampire.home.id);
				if (next != vampire.home) move(vampire, next, "flight");
			}
			if (vampires.size() > 1 && chance(0.006)) die(vampire, champion(nation), vampire.home, "struck");
		}
		for (Person beast : List.copyOf(weres)) if (weres.size() > 1 && chance(0.01) && !homes().isEmpty()) {
			Place place = pick(homes());
			annals.die(beast, champion(nationOf(place)), place, year, "struck", -1);
		}
		boolean blood = vampires.isEmpty() || vampires.size() < MOST_CURSED && chance(0.5);
		if (year < 25 || !blood && weres.size() >= MOST_CURSED || !chance(vampires.isEmpty() ? 0.05 : 0.015)) return;
		List<Place> holy = homes().stream().filter(h -> h.buildings.stream().anyMatch(b -> b.type().equals("temple") && b.deityId() >= 0)).toList();
		if (holy.isEmpty()) return;
		Place place = pick(holy);
		Structure temple = place.buildings.stream().filter(b -> b.type().equals("temple") && b.deityId() >= 0).findFirst().orElseThrow();
		Nation nation = nationOf(place);
		if (nation.race.equals("GOBLIN") || nation.race.equals("ELF")) return;
		Person sinner = settler(nation, place, between(22, 40));
		Peoples.Trade trade = pick(Peoples.TRADES.get(nation.race));
		sinner.job = trade.job();
		sinner.skills.add(new HistoricalFigure.Skill(trade.skill(), 100 * between(40, 160)));
		annals.note(year, "hf profaned structure", "hist_fig_id", sinner.id, "site_id", place.id, "structure_id", temple.id(), "action", 0);
		String kind = blood ? "DEITY_CURSE_VAMPIRE_" : "DEITY_CURSE_WEREBEAST_";
		sinner.fields.addAll(List.of(Curses.INTERACTION, kind + ++curses));
		annals.note(year, "hf does interaction", "doer_hfid", temple.deityId(), "target_hfid", sinner.id, "interaction", kind + curses, "site", place.id);
		dues.values().forEach(d -> d.remove(sinner));
		remember("HISTORICAL_FIGURE", sinner.id, sinner.name, nation);
		if (blood) {
			vampires.add(sinner);
		} else {
			weres.add(sinner);
			// Driven out, and nobody knows where they sleep.
			annals.join(sinner, nation.group, true);
			annals.note(year, "change hf state", "hfid", sinner.id, "state", "wandering", "reason", "none", "site_id", -1, "subregion_id", -1, "feature_layer_id", -1);
			sinner.home = null;
			folk.remove(sinner);
		}
	}

	/** Every few generations somebody cannot accept that people die. */
	private void learnSecrets() {
		long standing = towers.stream().filter(t -> t.owner >= 0).count();
		boolean late = standing == 0 && year > peoples.years - 45;
		if (year < 30 || standing >= 3 || !chance(late ? 0.25 : 0.014)) return;
		List<Nation> able = peoples.of("HUMAN", "DWARF").stream().filter(n -> !n.homes.isEmpty()).toList();
		if (able.isEmpty()) return;
		Nation nation = pick(able);
		exiles.removeIf(e -> !e.isAlive());
		Person exile = exiles.isEmpty() || chance(0.4) ? null : exiles.removeFirst();
		Place tower = peoples.lair("tower", 3, t -> land.evilness[t] >= 66);
		if (tower == null) return;
		Group circle = annals.group(tongue.council(), nation.race, "outcast", null);
		tower.civ = tower.owner = circle.id;
		tower.council = circle;
		tower.founded = year;
		Person master = exile;
		if (master == null) {
			master = necromancer(nation, between(26, 42));
			WrittenContent secret = peoples.write("The Secrets of Life and Death", "manual", master, List.of("serious"), new WrittenContent.Reference("INTERACTION", -1));
			Artifact slab = annals.treasure(tongue.treasure(), "slab", "", "slate", "a slate slab", null, master, master, tower, year, secret);
			secrets.add(slab.id());
			annals.note(year, "hf learns secret", "student_hfid", master.id, "teacher_hfid", -1, "artifact_id", slab.id(), "interaction", "SECRET_1");
		}
		annals.note(year, "created site", "civ_id", circle.id, "site_civ_id", circle.id, "site_id", tower.id);
		enter(master, tower);
		annals.appoint(master, circle, "master", "mistress", year);
		tower.leader = master;
		peoples.add(nation, tower, "tower", null, null, List.of(master));
		towers.add(tower);
		for (int i = between(1, 3); i > 0; i--) teach(nation, master, tower);
		remember("HISTORICAL_FIGURE", master.id, master.name, nation);
		sign("death", 5);
	}

	private Person necromancer(Nation nation, int age) {
		Person one = peoples.born(nation, year - age);
		one.kin.clear();
		one.job = "necromancer";
		one.fields.addAll(List.of("interaction_knowledge", "SECRET_1"));
		one.skills.add(new HistoricalFigure.Skill("WRITING", 100 * between(40, 160)));
		return one;
	}

	private void enter(Person one, Place tower) {
		one.places.clear();
		annals.join(one, tower.council, false);
		annals.settle(one, tower, "home site building", 0, year);
	}

	private void teach(Nation nation, Person master, Place tower) {
		Person pupil = necromancer(nation, between(20, 36));
		annals.link(pupil, "master", master, 100);
		annals.link(master, "apprentice", pupil, 100);
		annals.note(year, "hf learns secret", "student_hfid", pupil.id, "teacher_hfid", master.id, "artifact_id", -1, "interaction", "SECRET_1");
		enter(pupil, tower);
	}

	/** What a tower does to those around it, until somebody ends it. */
	private void darken(Place tower) {
		if (tower.owner < 0) return;
		Person master = tower.leader;
		if (chance(0.05)) annals.note(year, "hf performed horrible experiments", "group_hfid", master.id, "site_id", tower.id, "subregion_id", -1, "structure_id", 0);
		if (tower.people.stream().filter(Person::isAlive).count() < 4 && chance(0.03)) teach(peoples.of(master.race).getFirst(), master, tower);
		List<Place> near = homes().stream().filter(h -> distance(h, tower) <= PROWL).toList();
		if (near.isEmpty() || !chance(0.05)) return;
		Place target = pick(near);
		Nation nation = nationOf(target);
		long standing = towers.stream().filter(t -> t.owner >= 0).count();
		if (chance(0.3) && standing > 1) {
			fall(tower, nation);
			return;
		}
		List<Integer> events = new ArrayList<>(List.of(annals.note(year, "hf attacked site", "attacker_hfid", master.id, "defender_civ_id", nation.group.id, "site_civ_id", target.council.id, "site_id", target.id)));
		Person victim = victim(nation, target);
		if (victim.isAlive() && victim != master) {
			events.add(die(victim, master, target, "struck"));
			if (!victim.isAlive() && chance(0.5)) annals.note(year, "hf revived", "hfid", victim.id, "site_id", target.id, "actor_hfid", master.id);
		}
		if (nationOf(target) == nation && !isLast(nation) && target.folk < 140 && chance(0.25)) {
			events.add(annals.note(year, "hf destroyed site", "attacker_hfid", master.id, "defender_civ_id", nation.group.id, "site_civ_id", target.council.id, "site_id", target.id));
			remember("SITE", target.id, target.name, nation);
			empty(target, 0.4);
		}
		annals.affair("beast attack", "", year, year, -1, nation.group.id, target.id, -1, events, "defending_enid", nation.group.id, "ordinal", 1, "attacker_hfid", master.id);
		sign("death", 4);
		remember("HISTORICAL_FIGURE", master.id, master.name, nation);
	}

	/** An army breaks a tower open. The slab goes where nobody should read it, or stays below the rubble. */
	private void fall(Place tower, Nation nation) {
		Person hero = champion(nation);
		int event = annals.note(year, "destroyed site", "attacker_civ_id", nation.group.id, "defender_civ_id", tower.council.id, "site_civ_id", tower.council.id, "site_id", tower.id);
		boolean kept = chance(0.4);
		for (Person one : List.copyOf(tower.people)) {
			if (!one.isAlive()) continue;
			if (one != tower.leader && chance(0.35)) {
				one.groups.clear();
				one.places.clear();
				tower.council.members.remove(one.id);
				annals.note(year, "change hf state", "hfid", one.id, "state", "wandering", "reason", "flight", "site_id", -1, "subregion_id", -1, "feature_layer_id", -1);
				exiles.add(one);
				continue;
			}
			annals.die(one, hero, tower, year, "struck", -1);
			for (int treasure : List.copyOf(one.holds)) {
				if (kept) {
					carryOff(treasure, hero, nation.capital());
				} else {
					annals.give(treasure, tower, null);
					annals.note(year, "artifact lost", "artifact_id", treasure, "site_id", tower.id);
				}
			}
		}
		tower.owner = -1;
		tower.people.clear();
		holiday(nation, event, 0.7);
		sign("hero", 4);
		remember("HISTORICAL_FIGURE", hero.id, hero.name, nation);
	}

	// --- Plots -----------------------------------------------------------------------------------------------------------

	private void scheme(Nation nation) {
		if (nation.homes.isEmpty() || nation.race.equals("KOBOLD") || !chance(0.008 + 0.0007 * nation.homes.size())) return;
		List<Place> large = nation.homes.stream().filter(h -> h.leader != null && h.leader.isAlive() && (Peoples.isLarge(h) || nation.race.equals("ELF"))).toList();
		if (large.isEmpty()) return;
		Place place = pick(large);
		Person villain = settler(nation, place, between(28, 50)), hand = settler(nation, place, between(20, 36));
		villain.job = "trader";
		hand.job = pick(List.of("thief", "standard", "hunter"));
		List<Integer> goods = annals.treasures.stream().filter(a -> a.siteId() == place.id && !secrets.contains(a.id())).map(Artifact::id).toList();
		boolean throne = place == nation.capital() && nation.ruler != null && nation.ruler.home == place && !nation.ruler.race.startsWith("DEMON");
		if (chance(0.5)) annals.note(year, chance(0.5) ? "treasury robbed" : "stores burned", "site_id", place.id, Crime.VILLAIN, villain.id, Crime.HAND, hand.id);
		if (!goods.isEmpty() && chance(0.4)) {
			int prize = pick(goods);
			annals.give(prize, null, villain);
			annals.note(year, "artifact stolen", "artifact_id", prize, "hist_figure_id", villain.id, "site_id", place.id);
			if (chance(0.6)) {
				expose(nation, place, villain, Plan.TREASURE, prize, "theft");
				if (villain.isAlive()) {
					annals.give(prize, place, null);
					annals.note(year, "artifact stored", "artifact_id", prize, "unit_id", -1, "hist_figure_id", nation.ruler.id, "site_id", place.id);
				}
			}
			return;
		}
		Person target = throne ? nation.ruler : place.leader;
		int seat = throne ? nation.group.id : place.council.id;
		if (chance(0.45)) {
			expose(nation, place, villain, Plan.USURP, seat, "treason");
			return;
		}
		// The seat goes to the villain, whatever the family of the dead may say.
		Person ruler = nation.ruler;
		die(target, hand, place, "murdered", Crime.VILLAIN, villain.id, Crime.HAND, hand.id);
		if (!villain.isAlive() || nationOf(place) != nation) return;
		if (throne) crown(nation, villain);
		else {
			String title = Peoples.LEADERS.get(nation.race);
			place.leader = villain;
			lines.add(villain);
			annals.appoint(villain, place.council, title, title, year);
		}
		sign("strife", ruler == target ? 5 : 2);
		remember("HISTORICAL_FIGURE", villain.id, villain.name, nation);
	}

	private void expose(Nation nation, Place place, Person villain, Plan plan, int target, String crime) {
		annals.note(year, "villain exposed", "hfid", villain.id, "site_id", place.id, "plan", plan.name(), "target", target);
		annals.note(year, "hf convicted", "convicted_hfid", villain.id, "convicter_enid", place.council.id, "crime", crime, "site_id", place.id);
		remember("HISTORICAL_FIGURE", villain.id, villain.name, nation);
		if (chance(0.6)) die(villain, null, place, pick(List.of("exec beheaded", "exec drowned", "exec hacked to pieces")));
	}

	// --- What they made and wrote ----------------------------------------------------------------------------------------

	private void work(Nation nation) {
		if (nation.homes.isEmpty()) return;
		boolean pious = !nation.race.equals("GOBLIN") && !nation.race.equals("KOBOLD");
		if (pious && nation.faiths.size() < Math.min(nation.gods.size(), nation.race.equals("ELF") ? 1 : 4) && chance(0.045)) worship(nation);
		if (pious && !nation.faiths.isEmpty() && chance(0.02)) {
			int which = dice.nextInt(nation.faiths.size());
			Group faith = nation.faiths.get(which);
			nation.homes.stream().filter(h -> (Peoples.isLarge(h) || h.type.equals("forest retreat")) && h.buildings.stream().noneMatch(b -> b.type().equals("temple"))).findFirst().ifPresent(h -> temple(nation, h, faith));
		}
		if (annals.treasures.size() < MOST_TREASURES && !nation.race.equals("KOBOLD") && chance(nation.race.equals("DWARF") ? 0.04 : 0.014)) craft(nation);
		// The longer a people has been writing, the more it writes.
		if (pious && year > 8 && chance(Math.min(0.42, 0.08 + year * 0.0012))) compose(nation);
	}

	private void worship(Nation nation) {
		Set<Integer> known = nation.faiths.stream().map(f -> f.worship.getFirst()).collect(Collectors.toSet());
		Person god = nation.gods.stream().filter(g -> !known.contains(g.id)).findFirst().orElse(null);
		List<Place> seats = nation.homes.stream().filter(h -> Peoples.isLarge(h) || h.type.equals("forest retreat")).toList();
		if (god == null || seats.isEmpty()) return;
		Place seat = seats.stream().filter(h -> h.buildings.stream().noneMatch(b -> b.type().equals("temple"))).findFirst().orElse(seats.getFirst());
		Group faith = annals.group(tongue.faith(), nation.race, "religion", nation.group);
		faith.worship.add(god.id);
		nation.faiths.add(faith);
		annals.note(year, "entity created", "entity_id", faith.id, "site_id", seat.id, "structure_id", -1);
		temple(nation, seat, faith);
		holiday(nation, annals.lastNote(), 0.35);
		remember("HISTORICAL_FIGURE", god.id, god.name, nation);
	}

	private void temple(Nation nation, Place place, Group faith) {
		peoples.add(nation, place, "temple", faith, annals.people.get(faith.worship.getFirst()), List.of());
		annals.note(year, "created structure", "civ_id", nation.group.id, "site_civ_id", place.council.id, "builder_hfid", -1, "site_id", place.id, "structure_id", place.buildings.getLast().id());
	}

	private void craft(Nation nation) {
		Place home = chance(0.5) ? nation.capital() : pick(nation.homes);
		List<Person> able = folk.stream().filter(p -> p.home == home && isGrown(p) && p.race.equals(nation.race)).toList();
		Person maker = able.isEmpty() || chance(0.4) ? settler(nation, home, between(20, 45)) : pick(able);
		Object[] mood = nation.race.equals("DWARF") && chance(0.7) ? new Object[] {"mood", pick(List.of("FEY", "SECRETIVE", "POSSESSED"))} : new Object[0];
		boolean arms = chance(0.5);
		Person hero = !arms ? chance(0.4) ? nation.ruler : null : chance(0.6) ? champion(nation) : null;
		int made = peoples.forge(maker, home, hero != null && !hero.race.startsWith("DEMON") ? hero : null, year, arms, mood);
		remember("ARTIFACT", made, annals.treasures.get(made).name(), nation);
	}

	private static final Map<String, List<String>> TITLES = Map.of(
		"HISTORICAL_FIGURE", List.of("biography:The Life of %s", "poem:Lines for %s", "poem:%s at the Gate", "short story:What They Say of %s", "novel:%s and the Long Winter", "play:The Trial of %s", "essay:On %s", "musical composition:A Song for %s", "letter:To %s, Unanswered", "poem:Do Not Wake %s", "biography:%s, As I Knew Them"),
		"SITE", List.of("chronicle:The Founding of %s", "poem:The Bells of %s", "short story:The Last Lamp in %s", "atlas:The Roads to %s", "guide:A Stranger's Guide to %s", "essay:Why %s Matters", "musical composition:The Streets of %s", "novel:A Winter in %s", "poem:%s in the Rain", "chronicle:A Record of %s"),
		"ENTITY", List.of("chronicle:The Rise of %s", "essay:On the Customs of %s", "poem:The Oath of %s", "play:The Fall of %s", "chronicle:A History of %s"),
		Annals.NOTE, List.of("chronicle:An Account of %s", "poem:After %s", "musical composition:The March to %s", "short story:The Night Before %s", "letter:From One Who Saw %s", "play:%s"),
		"ARTIFACT", List.of("essay:On the Making of %s", "poem:%s", "short story:Who Carried %s", "manual:How %s Was Made"));
	private static final List<String> STYLES = List.of("melancholy", "serious", "florid", "mechanical", "cruel", "forceful", "witty", "tender", "satirical", "meandering", "concise");

	private void compose(Nation nation) {
		Place home = nation.homes.stream().filter(h -> Peoples.isLarge(h) && chance(0.6)).findFirst().orElse(nation.capital());
		List<Person> writers = folk.stream().filter(p -> p.home == home && isGrown(p) && p.job.equals("scholar") && !p.race.startsWith("DEMON")).toList();
		Person author;
		if (writers.isEmpty() || writers.size() < 3 && chance(0.12)) {
			author = settler(nation, home, between(22, 45));
			author.job = "scholar";
			author.skills.add(new HistoricalFigure.Skill("WRITING", 100 * between(40, 170)));
		} else {
			author = pick(writers);
		}
		// People write about what was in everybody's mouth, and mostly about their own.
		List<Matter> all = matters.stream().filter(m -> !m.kind.equals("ENTITY") || chance(0.5)).filter(m -> m.whose == nation || chance(0.15)).toList();
		if (all.isEmpty()) return;
		Matter matter = chance(0.6) ? pick(all.subList(Math.max(0, all.size() - 25), all.size())) : pick(all);
		String[] kind = pick(TITLES.get(matter.kind)).split(":", 2);
		String name = matter.name.startsWith("the ") ? matter.name : Tongue.headline(matter.name);
		// A person goes by their first name, unless there is little else to it.
		if (matter.kind.equals("HISTORICAL_FIGURE") && chance(0.5)) name = name.split(" ")[0];
		String title = Tongue.headline(kind[1].formatted(name));
		if (annals.writings.stream().anyMatch(w -> w.title().equals(title))) return;
		List<String> styles = new ArrayList<>(List.of(pick(STYLES)));
		if (chance(0.3)) styles.add(pick(STYLES.stream().filter(s -> !s.equals(styles.getFirst())).toList()));
		WrittenContent text = peoples.write(title, kind[0], author, List.copyOf(styles), new WrittenContent.Reference(matter.kind, matter.id));
		annals.note(year, "written content composed", "wc_id", text.id(), "hist_figure_id", author.id, "site_id", home.id, "subregion_id", -1);
		if (home.buildings.stream().noneMatch(b -> b.type().equals("library")) && chance(0.1)) peoples.add(nation, home, "library", null, null, List.of());
		if (chance(0.09)) annals.treasure(tongue.treasure(), "book", "", "calfskin", "a calfskin codex", home, null, author, home, year, text);
	}

	private static final int MOST_HOLIDAYS = 5;

	/** A people keeps the day on which something happened, if chance will have it. */
	private void holiday(Nation nation, int event, double odds) {
		if (nation.group.origins.size() >= MOST_HOLIDAYS || nation.homes.isEmpty() || nation.race.equals("KOBOLD") || !chance(odds)) return;
		List<Act> acts = new ArrayList<>(List.of(Act.values()));
		Collections.shuffle(acts, dice);
		int id = nation.group.origins.size();
		nation.group.fields.addAll(List.of(Occasion.FIELD, new Occasion(id, tongue.holiday(), List.copyOf(acts.subList(0, between(2, 3)))).toString()));
		nation.group.origins.put(id, event);
	}

	// --- Ages ------------------------------------------------------------------------------------------------------------

	/** Looks back, and names each time after what there was most of. */
	List<Era> ages() {
		List<Era> ages = new ArrayList<>(List.of(new Era(tongue.age("Beginnings"), -1)));
		Set<String> used = new HashSet<>();
		int start = between(8, 24);
		while (start < peoples.years - 12) {
			int end = Math.min(peoples.years, start + between(38, 80));
			if (peoples.years - end < 22) end = peoples.years;
			// Measured against the rest of history, or every age would be one of war.
			Map<String, Double> here = new TreeMap<>();
			for (Map.Entry<Integer, Map<String, Integer>> entry : signs.entrySet()) {
				int when = entry.getKey(), from = start, until = end;
				entry.getValue().forEach((what, count) -> here.merge(what, when >= from && when < until ? (double) count / (until - from) : -(double) count / peoples.years, Double::sum));
			}
			String most = here.entrySet().stream().filter(e -> !used.contains(e.getKey()) && e.getValue() > 0.03).max(Map.Entry.<String, Double>comparingByValue().thenComparing(Map.Entry.comparingByKey())).map(Map.Entry::getKey).orElse("peace");
			used.add(most);
			ages.add(new Era(tongue.age(nameOf(most)), start));
			start = end;
		}
		return ages;
	}

	private String nameOf(String sign) {
		if (sign.startsWith("beast ")) return Tongue.title(annals.people.get(Integer.parseInt(sign.substring(6))).name.split(" ")[0]);
		return pick(switch (sign) {
			case "war" -> List.of("Spears", "Banners", "Drums");
			case "ruin" -> List.of("Ashes", "Broken Gates", "Empty Halls");
			case "growth" -> List.of("Hearths", "New Roofs", "Open Roads");
			case "strife" -> List.of("Broken Crowns", "Daggers", "Many Kings");
			case "fall" -> List.of("the Fallen Realm", "Last Songs");
			case "plague" -> List.of("Sickness", "Silent Bells");
			case "death" -> List.of("Restless Graves", "Black Towers");
			case "hero" -> List.of("Heroes", "Bright Swords");
			case "conquest GOBLIN" -> List.of("the Goblin Tide", "Long Nights");
			case "conquest DWARF" -> List.of("the Dwarven Hammer", "Stone and Steel");
			case "conquest HUMAN" -> List.of("the Lords", "Wide Realms");
			case "conquest ELF" -> List.of("the Green Host", "Growing Woods");
			default -> List.of("Quiet Years", "Long Summers", "Plenty");
		});
	}
}
