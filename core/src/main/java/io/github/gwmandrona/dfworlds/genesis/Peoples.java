package io.github.gwmandrona.dfworlds.genesis;

import io.github.gwmandrona.dfworlds.genesis.Annals.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.season.*;
import java.util.*;
import java.util.function.IntPredicate;
import java.util.stream.IntStream;

/**
 * The first peoples of a new world: where they settle, whom they pray to, who rules them, and who lives in each of their towns,
 * with the wars, beasts and treasures of their first years. What happens after {@link #YEARS} is up to {@code living}.
 */
final class Peoples {
	/** How long the peoples have been in the world before its history goes on by itself. */
	static final int YEARS = 60;
	/** A settlement this close to another one would leave no land between them. */
	private static final double APART = 2.2;
	private static final int CAVERN_KINDS = 5;

	private record Trade(String job, String skill) {
	}

	/** One civilization while it spreads. */
	private static final class Nation {
		final String race;
		final Group group;
		final int speech;
		final List<Place> homes = new ArrayList<>(), ruins = new ArrayList<>();
		final List<Person> gods = new ArrayList<>();
		final List<Group> faiths = new ArrayList<>();
		Person ruler;

		Nation(String race, Group group, int speech) {
			this.race = race;
			this.group = group;
			this.speech = speech;
		}

		Place capital() { return homes.getFirst(); }
	}

	private static final Map<String, List<Trade>> TRADES = Map.of(
		"DWARF", trades("miner MINING mason MASONRY weaponsmith FORGE_WEAPON armorsmith FORGE_ARMOR metalsmith SMELT engraver DETAILSTONE jeweler CUTGEM carpenter CARPENTRY brewer BREWING farmer PLANT trader APPRAISAL mechanic MECHANICS hammerman HAMMER axeman AXE swordsman SWORD hammerman HAMMER"),
		"HUMAN", trades("farmer PLANT farmer PLANT fisherman FISH hunter SNEAK carpenter CARPENTRY mason MASONRY blacksmith FORGE_WEAPON trader APPRAISAL trader APPRAISAL weaver WEAVING leatherworker LEATHERWORK cook COOK scholar WRITING swordsman SWORD spearman SPEAR bowman BOW"),
		"ELF", trades("bowman BOW bowman BOW spearman SPEAR hunter SNEAK herbalist HERBALISM weaver WEAVING poet POETRY trader APPRAISAL bowyer BOWYER dancer DANCE"),
		"GOBLIN", trades("swordsman SWORD axeman AXE spearman SPEAR maceman MACE beast_trainer ANIMALTRAIN metalsmith FORGE_WEAPON miner MINING trapper TRAPPING"),
		"KOBOLD", trades("hunter SNEAK trapper TRAPPING thief SNEAK bowman BOW"));
	/** What a god can stand for. One line is one god's choice. */
	private static final List<String> DIVINE = List.of("mountains metals minerals", "death night silence", "sun light day", "agriculture fertility plants", "war valor fortresses", "oceans fish storms", "rivers rain water",
		"fire volcanos", "trade wealth luck", "family marriage hospitality", "wisdom writing scholarship", "moon dreams night", "crafts labor creation", "justice laws order", "thunder lightning storms", "music song dance", "healing mercy", "darkness lies trickery",
		"travelers freedom wind", "hunting animals", "jewels wealth beauty", "disease blight misery", "festivals revelry games", "oaths loyalty truth", "fate chaos gambling");
	private static final List<String> FORCES = List.of("nature trees plants", "nature animals seasons", "rivers trees rain");
	private static final Map<String, String[]> RULERS = Map.of("DWARF", new String[] {"king", "queen"}, "HUMAN", new String[] {"lord", "lady"}, "ELF", new String[] {"druid", "druid"},
		"GOBLIN", new String[] {"master", "master"}, "KOBOLD", new String[] {"chief", "chief"});
	private static final Map<String, String> LEADERS = Map.of("DWARF", "mayor", "HUMAN", "mayor", "ELF", "acorn elder", "GOBLIN", "overseer", "KOBOLD", "chieftain");

	private final Lands land;
	private final Tongue tongue;
	private final Random dice;
	private final Annals annals;
	private final List<Nation> nations = new ArrayList<>();
	private final Set<Integer> taken = new HashSet<>(), roads = new HashSet<>();
	private final List<Person> beasts = new ArrayList<>();
	private final List<Creature> creatures = new ArrayList<>();
	/** Luck of each tile. */
	private final double[] wish;

	Peoples(Lands land, Tongue tongue, long seed) {
		this.land = land;
		this.tongue = tongue;
		dice = new Random(seed);
		annals = new Annals(dice);
		wish = IntStream.range(0, land.size * land.size).mapToDouble(i -> dice.nextDouble()).toArray();
		creatures();
		settle();
		nations.forEach(this::believe);
		nations.forEach(this::rule);
		for (Nation nation : nations) nation.homes.forEach(home -> inhabit(nation, home));
		nations.forEach(this::pray);
		connect();
		wild();
		wars();
		raids();
		outcasts();
		treasures();
		graves();
	}

	Set<Integer> roads() { return roads; }

	void into(DfWorld.Builder world) {
		annals.into(world);
		world.creatures = List.copyOf(creatures);
		world.currentYear = YEARS;
		world.eras = List.of(new Era(tongue.age("Beginnings"), -1), new Era(tongue.age("Settlers"), 1));
	}

	private static List<Trade> trades(String text) {
		String[] words = text.split(" ");
		return IntStream.range(0, words.length / 2).mapToObj(i -> new Trade(words[2 * i].replace('_', ' '), words[2 * i + 1])).toList();
	}

	private <T> T pick(List<T> from) { return from.get(dice.nextInt(from.size())); }

	private boolean chance(double share) { return dice.nextDouble() < share; }

	/** Both included. */
	private int between(int least, int most) { return most <= least ? least : least + dice.nextInt(most - least + 1); }

	// --- Where they live -------------------------------------------------------------------------------------------------

	private boolean isFree(int tile, double apart) {
		return !land.isSea(tile) && !land.lake[tile] && land.peak[tile] == WorldTile.Peak.NONE && taken.stream().noneMatch(t -> land.distance(t, tile) < apart);
	}

	private boolean near(int tile, double reach, IntPredicate what) {
		int far = (int) Math.ceil(reach);
		for (int y = Math.max(0, land.y(tile) - far); y <= Math.min(land.size - 1, land.y(tile) + far); y++) for (int x = Math.max(0, land.x(tile) - far); x <= Math.min(land.size - 1, land.x(tile) + far); x++) {
			int other = y * land.size + x;
			if (land.distance(tile, other) <= reach && what.test(other)) return true;
		}
		return false;
	}

	/** How much a people likes a tile, from about 0 to 10, or less than nothing if nobody would live there. */
	private double liking(String type, int tile) {
		String biome = land.biome[tile].name();
		double heat = land.warmth[tile];
		boolean evil = land.evilness[tile] >= 66, forest = biome.startsWith("FOREST"), wet = biome.startsWith("SWAMP") || biome.startsWith("MARSH");
		boolean river = land.riverDirs[tile] != 0, coast = near(tile, 1, land::isSea);
		if (land.isMountain(tile) || biome.equals("GLACIER")) return -1;
		return wish[tile] * 1.5 + switch (type) {
			case "fortress", "mountain halls" -> !near(tile, 1, land::isMountain) || evil ? -9 : 6 + (river ? 1 : 0) + (heat < 0.2 ? -1 : 0);
			case "hillocks" -> evil ? -9 : 3 + (near(tile, 3, land::isMountain) ? 3 : 0) + (wet ? -1 : 0);
			case "town" -> evil || heat < 0.2 ? -9 : 4 + (river ? 2 : 0) + (coast ? 2.5 : 0) + (forest || wet ? -1 : 0) + (biome.startsWith("DESERT") ? -2 : 0);
			case "hamlet" -> evil || heat < 0.2 ? -9 : 4 + (river ? 1.5 : 0) + (biome.startsWith("GRASS") || biome.startsWith("SHRUB") ? 1.5 : 0) + (wet ? -1 : 0) + (biome.startsWith("DESERT") ? -2 : 0);
			case "forest retreat" -> evil || !forest ? -9 : 5 + (land.evilness[tile] < 33 ? 3 : 0) + (heat < 0.31 ? -2 : 0);
			case "dark fortress", "dark pits" -> 2 + (evil ? 6 : 0) + (land.evilness[tile] < 33 ? -9 : 0) + (biome.startsWith("TUNDRA") || biome.startsWith("DESERT") ? 1.5 : 0) + land.savagery[tile] / 40.0;
			default -> 3 + land.savagery[tile] / 40.0 + (near(tile, 2, land::isMountain) ? 2 : 0) + (evil ? -3 : 0);
		};
	}

	/** @return the best tile for a first settlement, or -1 */
	private int start(String type) {
		int best = -1;
		double most = 0;
		for (int i = 0; i < wish.length; i++) {
			if (!isFree(i, 5) || land.landmasses.get(land.landmass[i]).size() < 150) continue;
			double like = liking(type, i);
			if (like < 0) continue;
			int tile = i;
			double far = taken.stream().mapToDouble(t -> land.distance(t, tile)).min().orElse(12);
			double score = like + 0.55 * Math.min(far, 16);
			if (score > most) {
				most = score;
				best = i;
			}
		}
		return best;
	}

	/** @return the best tile for one more settlement of these people, not far from the others they have, or -1 */
	private int next(Nation nation, String type) {
		int best = -1;
		double most = -4;
		for (int i = 0; i < wish.length; i++) {
			if (!isFree(i, APART) || land.landmass[i] != land.landmass[nation.capital().tile]) continue;
			double like = liking(type, i);
			if (like < 0) continue;
			int tile = i;
			double own = nation.homes.stream().mapToDouble(h -> land.distance(h.tile, tile)).min().orElse(0);
			double others = nations.stream().filter(n -> n != nation).flatMap(n -> n.homes.stream()).mapToDouble(h -> land.distance(h.tile, tile)).min().orElse(9);
			// Not so close that fields meet, and not where someone else has settled already.
			double score = like - 0.45 * Math.abs(own - (type.equals("town") ? 7 : 3.6)) - (others < 3.5 ? 2 : 0);
			if (score > most) {
				most = score;
				best = i;
			}
		}
		return best;
	}

	private Place found(Nation nation, String type, int tile, int year) {
		Place place = annals.place(type, tongue.place(nation.race), tile, land.coord(tile), nation.group.id, year);
		place.council = annals.group(tongue.council(), nation.race, "sitegovernment", nation.group);
		place.owner = place.council.id;
		annals.note(year, "created site", "civ_id", nation.group.id, "site_civ_id", place.council.id, "site_id", place.id);
		taken.add(tile);
		return place;
	}

	private void settle() {
		List<String> order = new ArrayList<>(List.of("DWARF", "HUMAN", "ELF", "GOBLIN", "DWARF", "HUMAN", "ELF", "GOBLIN", "KOBOLD"));
		if (chance(0.5)) order.add("DWARF");
		if (chance(0.5)) order.add("HUMAN");
		if (chance(0.4)) order.add("KOBOLD");
		for (String race : order) {
			String type = switch (race) {
				case "DWARF" -> "fortress";
				case "HUMAN" -> "town";
				case "ELF" -> "forest retreat";
				case "GOBLIN" -> "dark fortress";
				default -> "cave";
			};
			int tile = start(type);
			if (tile < 0) continue;
			int speech = nations.size();
			tongue.learn(speech, race);
			Nation nation = new Nation(race, annals.group(tongue.nation(), race, "civilization", null), speech);
			nations.add(nation);
			nation.homes.add(found(nation, type, tile, 1));
		}
		// They take turns, so that nobody finds all the good land gone.
		Map<Nation, Deque<String>> plans = new LinkedHashMap<>();
		for (Nation nation : nations) {
			plans.put(nation, new ArrayDeque<>(switch (nation.race) {
				case "DWARF" -> plan("mountain halls", 1, "hillocks", between(2, 3), "fortress", between(0, 1), "hillocks", between(1, 2));
				case "HUMAN" -> plan("hamlet", between(2, 3), "town", 1, "hamlet", between(2, 3), "town", between(0, 1), "hamlet", between(1, 2));
				case "ELF" -> plan("forest retreat", between(2, 4));
				case "GOBLIN" -> plan("dark pits", between(3, 4));
				default -> plan("cave", between(0, 1));
			}));
		}
		for (int turn = 0; plans.values().stream().anyMatch(p -> !p.isEmpty()); turn++) {
			for (Map.Entry<Nation, Deque<String>> entry : plans.entrySet()) {
				if (entry.getValue().isEmpty()) continue;
				String type = entry.getValue().pop();
				int tile = next(entry.getKey(), type);
				if (tile >= 0) entry.getKey().homes.add(found(entry.getKey(), type, tile, Math.min(YEARS - 15, 3 + 5 * turn + dice.nextInt(5))));
			}
		}
	}

	private static List<String> plan(Object... kinds) {
		List<String> all = new ArrayList<>();
		for (int i = 0; i < kinds.length; i += 2) all.addAll(Collections.nCopies((Integer) kinds[i + 1], (String) kinds[i]));
		return all;
	}

	private static boolean isLarge(Place place) { return Set.of("town", "fortress", "mountain halls", "dark fortress").contains(place.type); }

	// --- Who they are ----------------------------------------------------------------------------------------------------

	private void believe(Nation nation) {
		if (nation.race.equals("GOBLIN") || nation.race.equals("KOBOLD")) return;
		boolean elves = nation.race.equals("ELF");
		List<String> choices = new ArrayList<>(elves ? FORCES : DIVINE);
		Collections.shuffle(choices, dice);
		for (String spheres : choices.subList(0, elves ? 1 : between(4, 6))) {
			Person god = annals.person(tongue.god(nation.speech), nation.race, -1);
			god.deity = !elves;
			god.force = elves;
			god.spheres = List.of(spheres.split(" "));
			nation.gods.add(god);
			nation.group.worship.add(god.id);
		}
		List<Act> acts = new ArrayList<>(List.of(Act.values()));
		for (int i = 0; i < 2; i++) {
			Collections.shuffle(acts, dice);
			nation.group.fields.addAll(List.of(Occasion.FIELD, new Occasion(i, tongue.holiday(), List.copyOf(acts.subList(0, between(2, 3)))).toString()));
		}
	}

	private Person born(Nation nation, int year) {
		Person person = annals.person(tongue.person(nation.speech), nation.race, year);
		if (!nation.gods.isEmpty() && chance(0.75)) annals.link(person, "deity", pick(nation.gods), between(10, 100));
		return person;
	}

	/** A line of rulers from the first year to now. Those who live forever, or nearly so, rule until somebody kills them. */
	private void rule(Nation nation) {
		String[] title = RULERS.get(nation.race);
		Place seat = nation.capital();
		if (nation.race.equals("GOBLIN") && nations.stream().filter(n -> n.race.equals("GOBLIN")).findFirst().orElseThrow() == nation) {
			Person demon = annals.being(tongue.beast(), "DEMON_1", "torture", "darkness", "lies");
			annals.join(demon, nation.group, false);
			annals.settle(demon, seat, "seat of power", -1, 1);
			annals.appoint(demon, nation.group, title[0], title[1], 1);
			nation.ruler = demon;
			beasts.add(demon);
			return;
		}
		int year = 1;
		Person ruler = born(nation, -between(20, 35));
		while (true) {
			int end = switch (nation.race) {
				case "HUMAN", "KOBOLD" -> ruler.birth + between(58, 80);
				case "DWARF" -> chance(0.6) ? year + between(18, 40) : YEARS + 1;
				default -> chance(0.3) ? year + between(20, 45) : YEARS + 1;
			};
			boolean last = end >= YEARS - 2;
			int crowned = year;
			if (last) {
				annals.join(ruler, nation.group, false);
				annals.appoint(ruler, nation.group, title[0], title[1], crowned);
				annals.settle(ruler, seat, "seat of power", -1, Math.max(crowned, 1));
				nation.ruler = ruler;
				marry(nation, ruler, seat);
				return;
			}
			annals.join(ruler, nation.group, true);
			annals.settle(ruler, seat, "seat of power", -1, Math.max(crowned, 1));
			seat.people.remove(ruler);
			ruler.places.clear();
			boolean mortal = nation.race.equals("HUMAN") || nation.race.equals("KOBOLD");
			annals.die(ruler, null, seat, end, mortal ? "old age" : "struck", -1);
			annals.appoint(ruler, nation.group, title[0], title[1], crowned);
			Person heir = born(nation, Math.max(ruler.birth + 18, end - between(19, 34)));
			annals.link(ruler, "child", heir, 100);
			annals.link(heir, ruler.sex == HistoricalFigure.MALE ? "father" : "mother", ruler, 100);
			ruler = heir;
			year = end;
		}
	}

	/** Finds someone to share a home with, and has children if they are old enough. @return everyone who joined */
	private List<Person> marry(Nation nation, Person one, Place home) {
		Person other = born(nation, one.birth + between(-5, 5));
		other.sex = 1 - one.sex;
		other.caste = other.sex == HistoricalFigure.MALE ? "MALE" : "FEMALE";
		annals.link(one, "spouse", other, 100);
		annals.link(other, "spouse", one, 100);
		List<Person> family = new ArrayList<>(List.of(other));
		int birth = Math.max(one.birth, other.birth) + between(19, 26), until = Math.min(YEARS - 1, Math.max(one.birth, other.birth) + 42);
		for (int n = between(0, 3); n > 0 && birth <= until; n--, birth += between(2, 6)) {
			Person child = born(nation, birth);
			for (Person parent : List.of(one, other)) {
				annals.link(parent, "child", child, 100);
				annals.link(child, parent.sex == HistoricalFigure.MALE ? "father" : "mother", parent, 100);
			}
			if (YEARS - birth < 18) child.job = "child";
			family.add(child);
		}
		for (Person person : family) if (home != null) moveIn(nation, person, home);
		return family;
	}

	private void moveIn(Nation nation, Person person, Place home) {
		annals.join(person, nation.group, false);
		annals.join(person, home.council, false);
		annals.settle(person, home, "home site building", -1, Math.clamp(person.birth, home.founded, YEARS));
	}

	private int adultBirth(String race) {
		return YEARS - switch (race) {
			case "HUMAN", "KOBOLD" -> between(20, 48);
			case "DWARF" -> between(22, 85);
			default -> between(22, 140);
		};
	}

	private void learn(Nation nation, Person person) {
		if (person.job.equals("child")) return;
		// Everybody has something they are good at, and grew better at it with the years.
		Trade trade = pick(TRADES.get(nation.race));
		person.job = trade.job;
		int years = Math.min(40, YEARS - person.birth - 15);
		person.skills.add(new HistoricalFigure.Skill(trade.skill, 100 * between(8, 20 + years * 5)));
		if (chance(0.3)) person.skills.add(new HistoricalFigure.Skill(pick(TRADES.get(nation.race)).skill, 100 * between(5, 60)));
	}

	private void inhabit(Nation nation, Place home) {
		int most = switch (home.type) {
			case "town" -> 17;
			case "fortress", "dark fortress" -> 15;
			case "mountain halls" -> 11;
			case "forest retreat" -> 9;
			default -> 7;
		};
		while (home.people.size() < most) {
			Person one = born(nation, adultBirth(nation.race));
			moveIn(nation, one, home);
			if (chance(0.55)) marry(nation, one, home);
		}
		for (Person person : home.people) if (person != nation.ruler) learn(nation, person);
		List<Person> grown = home.people.stream().filter(p -> !p.job.equals("child") && p != nation.ruler).toList();
		Person leader = grown.stream().min(Comparator.comparingInt(p -> p.birth)).orElseThrow();
		String title = LEADERS.get(nation.race);
		annals.appoint(leader, home.council, title, title, Math.max(home.founded, YEARS - between(1, 15)));
		for (int i = 0; i < grown.size() / 2; i++) {
			Person one = pick(grown), other = pick(grown);
			if (one == other || one.kin.stream().anyMatch(k -> k.figureId() == other.id) || one.feelings.stream().anyMatch(f -> f.figureId() == other.id)) continue;
			boolean soldiers = one.job.endsWith("man") && other.job.endsWith("man");
			annals.feel(one, other, chance(0.35) ? "jealous_relationship_grudge" : soldiers ? "war_buddy" : "childhood_friend");
		}
		build(nation, home, leader, grown);
	}

	private void build(Nation nation, Place home, Person leader, List<Person> grown) {
		Person ruler = home == nation.capital() ? nation.ruler : leader;
		boolean dwarves = nation.race.equals("DWARF");
		switch (home.type) {
			case "town", "fortress", "mountain halls" -> {
				add(nation, home, dwarves ? "mead hall" : "keep", null, null, List.of(ruler));
				Person host = grown.stream().filter(p -> p != leader).findFirst().orElse(leader);
				host.job = "tavern keeper";
				host.skills.addFirst(new HistoricalFigure.Skill("CONVERSATION", 100 * between(20, 120)));
				add(nation, home, "inn tavern", null, null, List.of(host));
				add(nation, home, dwarves ? "guildhall" : "market", null, null, List.of());
				if (home == nation.capital() || chance(0.35)) add(nation, home, "library", null, null, List.of());
				if (home == nation.capital()) add(nation, home, "dungeon", null, null, List.of());
			}
			case "dark fortress" -> add(nation, home, "dark tower", null, null, List.of(ruler));
			case "forest retreat" -> add(nation, home, "inn tavern", null, null, List.of());
			case "hillocks" -> add(nation, home, "mead hall", null, null, List.of(leader));
			default -> {
			}
		}
	}

	private void add(Nation nation, Place home, String type, Group faith, Person god, List<Person> residents) {
		home.buildings.add(new Structure(home.buildings.size(), type, tongue.house(), nation == null ? "" : tongue.word(nation.speech, 3), faith == null ? -1 : faith.id, god == null ? -1 : god.id,
			residents.stream().map(p -> p.id).toList(), Fields.EMPTY));
	}

	/** Orders that keep the temples, each for one god. */
	private void pray(Nation nation) {
		if (nation.race.equals("GOBLIN") || nation.race.equals("KOBOLD")) return;
		List<Place> seats = new ArrayList<>(nation.homes.stream().filter(h -> isLarge(h) || h.type.equals("forest retreat")).toList());
		for (int i = 0; i < Math.min(nation.gods.size(), nation.race.equals("ELF") ? 1 : between(2, 3)); i++) {
			Person god = nation.gods.get(i);
			Place seat = seats.get(i % seats.size());
			Group faith = annals.group(tongue.faith(), nation.race, "religion", nation.group);
			faith.worship.add(god.id);
			nation.faiths.add(faith);
			int year = between(seat.founded, YEARS - 5);
			Person priest = born(nation, adultBirth(nation.race));
			priest.job = "priest";
			moveIn(nation, priest, seat);
			priest.kin.removeIf(k -> k.type().equals("deity"));
			annals.link(priest, "deity", god, 100);
			annals.appoint(priest, faith, "high priest", "high priestess", Math.max(year, Math.min(YEARS, priest.birth + 20)));
			add(nation, seat, "temple", faith, god, List.of(priest));
			if (seats.size() > i + 1 && chance(0.5)) add(nation, seats.get(i + 1), "temple", faith, god, List.of());
			for (Place place : List.of(seat)) for (Person person : place.people) {
				if (person != priest && person.kin.stream().anyMatch(k -> k.type().equals("deity") && k.figureId() == god.id) && chance(0.6)) annals.join(person, faith, false);
			}
		}
	}

	// --- Roads -----------------------------------------------------------------------------------------------------------

	private void connect() {
		List<Place> large = new ArrayList<>();
		for (Nation nation : nations) if (nation.race.equals("DWARF") || nation.race.equals("HUMAN")) nation.homes.stream().filter(Peoples::isLarge).forEach(large::add);
		Map<Integer, Integer> joined = new HashMap<>();
		large.forEach(p -> joined.put(p.id, p.id));
		record Pair(Place one, Place other, double far) {
		}
		List<Pair> pairs = new ArrayList<>();
		for (int i = 0; i < large.size(); i++) for (int j = 0; j < i; j++) pairs.add(new Pair(large.get(i), large.get(j), land.distance(large.get(i).tile, large.get(j).tile)));
		pairs.sort(Comparator.comparingDouble(Pair::far).thenComparingInt(p -> p.one.id).thenComparingInt(p -> p.other.id));
		for (Pair pair : pairs) {
			int a = joined.get(pair.one.id), b = joined.get(pair.other.id);
			if (a == b || pair.far > 22 || !road(pair.one, pair.other)) continue;
			joined.replaceAll((k, v) -> v == a ? b : v);
		}
		for (Nation nation : nations) {
			if (!nation.race.equals("HUMAN") && !nation.race.equals("DWARF")) continue;
			for (Place home : nation.homes) {
				if (isLarge(home)) continue;
				nation.homes.stream().filter(Peoples::isLarge).min(Comparator.comparingDouble(h -> land.distance(h.tile, home.tile))).filter(h -> land.distance(h.tile, home.tile) < 7 && chance(0.6)).ifPresent(h -> road(home, h));
			}
		}
		for (int tile : roads.stream().sorted().toList()) {
			if (land.riverDirs[tile] != 0) annals.roads.add(new WorldConstruction(annals.roads.size(), tongue.bridge(), "bridge", List.of(land.coord(tile))));
		}
	}

	private boolean road(Place from, Place to) {
		List<Integer> way = land.way(from.tile, to.tile, roads);
		if (way.isEmpty() || way.size() > 40) return false;
		// Where there is a road already, only what is missing is built.
		if (!roads.containsAll(way)) annals.roads.add(new WorldConstruction(annals.roads.size(), tongue.road(), "road", way.stream().map(land::coord).toList()));
		roads.addAll(way);
		return true;
	}

	// --- Beasts ----------------------------------------------------------------------------------------------------------

	private void creature(String id, String one, String many, String... flags) { creatures.add(new Creature(id, one, many, Set.of(flags))); }

	private void creatures() {
		for (String[] people : new String[][] {{"DWARF", "dwarf", "dwarves"}, {"HUMAN", "human", "humans"}, {"ELF", "elf", "elves"}, {"GOBLIN", "goblin", "goblins"}, {"KOBOLD", "kobold", "kobolds"}}) {
			creature(people[0], people[1], people[2], "has_male", "has_female", "occurs_as_entity_race");
		}
		for (String beast : List.of("DRAGON dragon", "HYDRA hydra", "BIRD_ROC roc", "COLOSSUS_BRONZE bronze_colossus")) {
			String one = beast.split(" ")[1].replace('_', ' ');
			creature(beast.split(" ")[0], one, one.endsWith("s") ? "bronze colossuses" : one + "s", "has_any_megabeast");
		}
		for (String beast : List.of("cyclops cyclopes", "ettin ettins", "giant giants", "minotaur minotaurs")) creature(beast.split(" ")[0].toUpperCase(Locale.ROOT), beast.split(" ")[0], beast.split(" ")[1], "has_any_semimegabeast");
		List<String> looks = shuffled("ash bile bone cinder dusk ember gloom grave iron marsh murk night rust salt shadow slime smoke soot thorn"), shapes = shuffled("brute fiend horror monster spirit stalker");
		for (int i = 0; i < 6; i++) creature("DEMON_" + (i + 1), looks.get(i) + " " + shapes.get(i), looks.get(i) + " " + shapes.get(i) + "s", body("generated"));
		List<String> kin = shuffled("crone hag hunter lurker ogre prowler");
		for (int i = 0; i < 2; i++) creature("NIGHT_CREATURE_" + (i + 1), looks.get(6 + i) + " " + kin.get(i), looks.get(6 + i) + " " + kin.get(i) + "s", "generated", "has_any_night_creature_hunter", "has_any_grasp", "has_male", "has_female");
		for (int i = 0; i < 8; i++) creature("FORGOTTEN_BEAST_" + (i + 1), "forgotten beast", "forgotten beasts", body("generated", "has_any_feature_beast"));
		for (int i = 0; i < 2; i++) creature("TITAN_" + (i + 1), "titan", "titans", body("generated", "has_any_titan"));
	}

	private List<String> shuffled(String words) {
		List<String> all = new ArrayList<>(List.of(words.split(" ")));
		Collections.shuffle(all, dice);
		return all;
	}

	/** What the mod draws a made-up beast from. */
	private String[] body(String... always) {
		List<String> flags = new ArrayList<>(List.of(always));
		if (chance(0.35)) flags.add("has_any_flier");
		if (chance(0.4)) flags.add("has_any_grasp");
		if (chance(0.3)) flags.add("has_any_not_living");
		if (chance(0.7)) flags.add("has_any_not_fireimmune");
		flags.add("has_any_natural");
		return flags.toArray(String[]::new);
	}

	/** @return a tile far from towns that this suits best, or -1 */
	private int wilderness(double apart, IntPredicate rather) {
		int best = -1;
		double most = -1;
		for (int i = 0; i < wish.length; i++) {
			if (!isFree(i, apart) || land.isMountain(i) || land.riverDirs[i] != 0 || land.biome[i] == Biome.GLACIER) continue;
			int tile = i;
			double home = nations.stream().flatMap(n -> n.homes.stream()).mapToDouble(h -> land.distance(h.tile, tile)).min().orElse(0);
			// Within reach of some town, or nobody would ever hear of it.
			double score = (rather.test(i) ? 4 : 0) - 0.3 * Math.max(0, home - 7) + 5 * dice.nextDouble() + 10;
			if (score > most) {
				most = score;
				best = i;
			}
		}
		return best;
	}

	private Place lair(String type, double apart, IntPredicate rather) {
		int tile = wilderness(apart, rather);
		if (tile < 0) return null;
		taken.add(tile);
		return annals.place(type, tongue.place(""), tile, land.coord(tile), -1, 1);
	}

	private void wild() {
		List<String[]> kinds = new ArrayList<>();
		for (String kind : List.of("DRAGON fire,wealth", "HYDRA -", "BIRD_ROC -", "COLOSSUS_BRONZE -", "CYCLOPS -", "ETTIN -", "GIANT -", "MINOTAUR -", "TITAN_1 storms,sky")) kinds.add(kind.split(" "));
		if (chance(0.5)) kinds.add(new String[] {"DRAGON", "fire,wealth"});
		if (chance(0.5)) kinds.add(new String[] {"GIANT", "-"});
		if (chance(0.5)) kinds.add(new String[] {"TITAN_2", "nature,trees"});
		for (String[] kind : kinds) {
			Place lair = lair(kind[0].equals("MINOTAUR") ? "labyrinth" : kind[0].startsWith("TITAN") ? "shrine" : "lair", 2.9, kind[0].equals("DRAGON") || kind[0].equals("BIRD_ROC") ? t -> near(t, 2, land::isMountain) : t -> land.savagery[t] >= 66);
			if (lair == null) continue;
			boolean paired = !kind[0].startsWith("COLOSSUS") && !kind[0].startsWith("TITAN");
			String[] spheres = kind[1].equals("-") ? new String[0] : kind[1].split(",");
			Person beast = paired ? annals.person(tongue.beast(), kind[0], -1) : annals.being(tongue.beast(), kind[0], spheres);
			beast.spheres = List.of(spheres);
			house(beast, lair);
			beasts.add(beast);
		}
		for (int i = 0; i < between(3, 4); i++) {
			Place lair = lair("lair", 2.5, t -> land.evilness[t] >= 66);
			if (lair == null) continue;
			Person troll = annals.person(tongue.beast(), "NIGHT_CREATURE_" + (1 + i % 2), -1);
			house(troll, lair);
			beasts.add(troll);
		}
		int[] lands = IntStream.range(0, land.landmasses.size()).filter(i -> land.landmasses.get(i).size() >= 150).toArray();
		for (int i = 0; i < 8; i++) {
			int layer = i % 3;
			Person beast = annals.being(tongue.beast(), "FORGOTTEN_BEAST_" + (i + 1));
			beast.fields.addAll(List.of("cavern_region", String.valueOf(lands[i % lands.length] * CAVERN_KINDS + layer), "cavern_layer", String.valueOf(layer)));
		}
	}

	private void house(Person beast, Place lair) {
		beast.places.add(new HistoricalFigure.SiteLink("lair", lair.id, -1, -1));
		lair.people.add(beast);
	}

	private List<Nation> of(String... races) { return nations.stream().filter(n -> List.of(races).contains(n.race)).toList(); }

	private Nation neighbour(Nation nation, List<Nation> among) {
		return among.stream().filter(n -> n != nation).min(Comparator.comparingDouble((Nation n) -> land.distance(n.capital().tile, nation.capital().tile)).thenComparingInt(n -> n.group.id)).orElse(null);
	}

	/** Settlements that did not last. They lie in the land of the people who built them. */
	private Place ruin(Nation nation, int founded) {
		String type = nation.race.equals("DWARF") ? pick(List.of("fortress", "hillocks")) : nation.race.equals("ELF") ? "forest retreat" : nation.race.equals("GOBLIN") ? "dark pits" : pick(List.of("hamlet", "tower", "hamlet"));
		int tile = next(nation, type);
		if (tile < 0) return null;
		Place place = found(nation, type, tile, founded);
		place.owner = -1;
		nation.ruins.add(place);
		return place;
	}

	private Person fallen(Nation nation, Place home, int year) {
		Person person = born(nation, year - between(19, 50));
		Trade trade = pick(TRADES.get(nation.race));
		person.job = trade.job;
		annals.join(person, nation.group, true);
		if (home != null && home.council != null) annals.join(person, home.council, true);
		return person;
	}

	private void wars() {
		for (Nation goblins : of("GOBLIN")) {
			Nation enemy = neighbour(goblins, of("DWARF", "HUMAN", "ELF"));
			if (enemy != null) war(goblins, enemy, between(18, 28), -1, 3);
			Nation second = enemy == null ? null : neighbour(goblins, of("DWARF", "HUMAN", "ELF").stream().filter(n -> n != enemy).toList());
			if (second != null && chance(0.7)) {
				int start = between(20, 35);
				war(goblins, second, start, start + between(6, 14), 2);
			}
		}
		// Neighbours quarrel over land as well, but not forever.
		List<Nation> others = of("HUMAN", "ELF", "DWARF");
		Nation one = pick(others), other = neighbour(one, others);
		int start = between(24, 44);
		if (other != null) war(one, other, start, start + between(3, 9), 2);
	}

	private void war(Nation attackers, Nation defenders, int start, int end, int battles) {
		int war = annals.affair("war", tongue.war(), start, end, attackers.group.id, defenders.group.id, -1, -1, List.of(), "aggressor_ent_id", attackers.group.id, "defender_ent_id", defenders.group.id);
		annals.add(war, annals.note(start, "war declared", "aggressor_ent_id", attackers.group.id, "defender_ent_id", defenders.group.id, "site_id", -1, "reason", "", "target", -1));
		int last = end < 0 ? YEARS - 6 : end;
		for (int i = 0; i < battles; i++) {
			int year = start + (last - start) * i / battles;
			boolean razed = i == 0;
			// The first blow falls on a place that is gone now. Later ones were beaten back.
			List<Place> targets = defenders.homes.stream().filter(h -> h.founded < year && (isLarge(h) || !h.type.equals("cave"))).toList();
			Place target = razed ? ruin(defenders, Math.max(2, start - between(6, 14))) : pick(targets);
			if (target == null) target = pick(targets);
			battle(war, attackers, defenders, target, year, razed && target.owner < 0);
		}
		if (end >= 0) annals.add(war, annals.note(end, "peace accepted", "topic", "peace", "source", defenders.group.id, "destination", attackers.group.id, "site_id", -1));
	}

	private void battle(int war, Nation attackers, Nation defenders, Place target, int year, boolean razed) {
		int general = -1, losses = between(8, 30), fallen = between(14, 40);
		List<Integer> events = new ArrayList<>();
		Person hero = attackers.homes.getFirst().people.stream().filter(p -> p.isAlive() && p.birth + 18 <= year && !p.job.equals("child")).min(Comparator.comparingInt(p -> p.birth)).orElse(null);
		if (hero != null) general = hero.id;
		events.add(annals.note(year, "attacked site", "attacker_civ_id", attackers.group.id, "defender_civ_id", defenders.group.id, "site_civ_id", target.council.id, "site_id", target.id, "attacker_general_hfid", general, "defender_general_hfid", -1));
		for (int i = between(3, 5); i > 0; i--) {
			boolean defender = chance(razed ? 0.8 : 0.5);
			Person victim = defender ? fallen(defenders, target, year) : fallen(attackers, null, year);
			List<Person> able = (defender ? attackers : defenders).homes.stream().flatMap(h -> h.people.stream()).filter(p -> p.isAlive() && p.birth + 18 <= year && !p.job.equals("child")).toList();
			if (able.isEmpty()) able = List.of(fallen(defender ? attackers : defenders, null, year));
			events.add(annals.die(victim, pick(able), target, year, "struck", -1));
		}
		annals.affair("battle", tongue.battle(), year, year, attackers.group.id, defenders.group.id, target.id, war, events, "war_eventcol", war, "attacking_squad_race", attackers.race, "attacking_squad_number", losses + between(20, 90),
			"attacking_squad_deaths", losses, "defending_squad_race", defenders.race, "defending_squad_number", fallen + between(5, 40), "defending_squad_deaths", fallen, "outcome", razed ? "attacker won" : "defender won",
			"coords", target.at.x() + "," + target.at.y());
		if (!razed) return;
		int end = annals.note(year, "destroyed site", "attacker_civ_id", attackers.group.id, "defender_civ_id", defenders.group.id, "site_civ_id", target.council.id, "site_id", target.id);
		annals.affair("site conquered", "", year, year, attackers.group.id, defenders.group.id, target.id, war, List.of(end), "war_eventcol", war, "ordinal", 1, "attacking_enid", attackers.group.id, "defending_enid", defenders.group.id);
	}

	/** What the beasts did. One of them destroyed a whole village. */
	private void raids() {
		List<Nation> victims = of("DWARF", "HUMAN", "ELF");
		boolean ravaged = false;
		for (Person beast : beasts) {
			if (beast.places.isEmpty() || beast.race.startsWith("DEMON") || beast.race.startsWith("TITAN")) continue;
			Place lair = annals.places.get(beast.places.getFirst().siteId() - 1);
			Place near = victims.stream().flatMap(n -> n.homes.stream()).min(Comparator.comparingDouble((Place h) -> land.distance(h.tile, lair.tile)).thenComparingInt(h -> h.id)).orElseThrow();
			Nation nation = victims.stream().filter(n -> n.homes.contains(near)).findFirst().orElseThrow();
			for (int i = between(1, 3); i > 0; i--) {
				int year = between(Math.min(near.founded + 1, YEARS - 2), YEARS - 1);
				Place target = near;
				boolean razed = !ravaged && beast.race.equals("DRAGON");
				if (razed) {
					year = between(20, 45);
					Place gone = ruin(nation, between(4, 14));
					razed = gone != null;
					if (razed) target = gone;
					ravaged = true;
				}
				List<Integer> events = new ArrayList<>(List.of(annals.note(year, "hf attacked site", "attacker_hfid", beast.id, "defender_civ_id", nation.group.id, "site_civ_id", target.council.id, "site_id", target.id)));
				for (int dead = between(1, razed ? 4 : 2); dead > 0; dead--) {
					events.add(annals.die(fallen(nation, target, year), beast, target, year, beast.race.equals("DRAGON") ? "burned in dragon fire" : "struck", -1));
				}
				if (razed) events.add(annals.note(year, "hf destroyed site", "attacker_hfid", beast.id, "defender_civ_id", nation.group.id, "site_civ_id", target.council.id, "site_id", target.id));
				annals.affair("beast attack", "", year, year, -1, nation.group.id, target.id, -1, events, "defending_enid", nation.group.id, "ordinal", i, "attacker_hfid", beast.id);
			}
		}
		// Not every village ends in fire. Some are just left.
		Nation tired = pick(of("HUMAN", "DWARF"));
		Place left = ruin(tired, between(3, 12));
		if (left != null) annals.note(between(24, 50), "site died", "civ_id", tired.group.id, "site_civ_id", left.council.id, "site_id", left.id);
	}

	// --- Those who live apart --------------------------------------------------------------------------------------------

	private void outcasts() {
		List<Nation> humans = of("HUMAN");
		for (int i = 0; i < 1 + dice.nextInt(2); i++) {
			Place tower = lair("tower", 3, t -> land.evilness[t] >= 66);
			if (tower == null) continue;
			Nation nation = humans.get(i % humans.size());
			int year = between(22, 38);
			Group circle = annals.group(tongue.council(), nation.race, "outcast", null);
			tower.civ = tower.owner = circle.id;
			tower.council = circle;
			tower.founded = year;
			annals.note(year, "created site", "civ_id", circle.id, "site_civ_id", circle.id, "site_id", tower.id);
			Person master = null;
			for (int k = 0; k < 3; k++) {
				Person one = born(nation, year - between(24, 40) + 6 * k);
				one.kin.clear();
				one.job = "necromancer";
				one.fields.addAll(List.of("interaction_knowledge", "SECRET_1"));
				one.skills.add(new HistoricalFigure.Skill("WRITING", 100 * between(40, 160)));
				annals.join(one, circle, false);
				annals.settle(one, tower, "home site building", 0, year + 3 * k);
				if (master == null) {
					annals.appoint(one, circle, "master", "mistress", year);
					WrittenContent secret = write("The Secrets of Life and Death", "manual", one, List.of("serious"), new WrittenContent.Reference("INTERACTION", -1));
					Artifact slab = annals.treasure(tongue.treasure(), "slab", "", "slate", "a slate slab", null, one, one, tower, year, secret);
					annals.note(year - 1, "hf learns secret", "student_hfid", one.id, "teacher_hfid", -1, "artifact_id", slab.id(), "interaction", "SECRET_1");
					master = one;
				} else {
					annals.link(one, "master", master, 100);
					annals.link(master, "apprentice", one, 100);
					annals.note(year + 3 * k, "hf learns secret", "student_hfid", one.id, "teacher_hfid", master.id, "artifact_id", -1, "interaction", "SECRET_1");
				}
			}
			add(nation, tower, "tower", null, null, List.of(master));
		}
		for (int i = between(3, 5); i > 0; i--) {
			Place camp = lair("camp", APART, roads::contains);
			if (camp == null) continue;
			Nation nation = pick(of("HUMAN", "HUMAN", "DWARF", "GOBLIN"));
			int year = between(YEARS - 14, YEARS - 2);
			Group band = annals.group(tongue.gang(), nation.race, "nomadicgroup", null);
			camp.civ = camp.owner = band.id;
			camp.council = band;
			annals.note(year, "created site", "civ_id", band.id, "site_civ_id", band.id, "site_id", camp.id);
			for (int k = between(3, 5); k > 0; k--) {
				Person one = born(nation, adultBirth(nation.race));
				Trade trade = pick(List.of(new Trade("swordsman", "SWORD"), new Trade("axeman", "AXE"), new Trade("bowman", "BOW")));
				one.job = trade.job;
				one.skills.add(new HistoricalFigure.Skill(trade.skill, 100 * between(40, 160)));
				annals.join(one, band, false);
				annals.settle(one, camp, "home site building", -1, year);
				if (camp.people.size() == 1) annals.appoint(one, band, "boss", "boss", year);
			}
		}
		Person lord = beasts.stream().filter(b -> b.race.equals("DEMON_1")).findFirst().orElse(null);
		Place vault = lord == null ? null : lair("vault", 3, t -> near(t, 2, land::isMountain));
		if (vault != null) annals.treasure(tongue.treasure(), "slab", "", "bismuth", "a bismuth slab with one name on it", vault, null, lord, vault, 1, null);
	}

	// --- What they made --------------------------------------------------------------------------------------------------

	private WrittenContent write(String title, String type, Person author, List<String> styles, WrittenContent.Reference... about) {
		WrittenContent text = new WrittenContent(annals.writings.size(), title, type, author.id, styles, List.of(about));
		annals.writings.add(text);
		return text;
	}

	private record Thing(String type, String subtype, String article, List<String> materials) {
	}

	private static final List<String> METALS = List.of("steel", "silver", "bronze", "iron", "gold"), FINE = List.of("gold", "silver", "platinum", "electrum"), SOFT = List.of("bone", "oak", "maple", "ivory");
	private static final List<Thing> THINGS = List.of(new Thing("weapon", "battle axe", "a", METALS), new Thing("weapon", "short sword", "a", METALS), new Thing("weapon", "war hammer", "a", METALS), new Thing("weapon", "spear", "a", METALS),
		new Thing("helm", "helm", "a", METALS), new Thing("shield", "shield", "a", METALS), new Thing("crown", "", "a", FINE), new Thing("ring", "", "a", FINE), new Thing("amulet", "", "an", SOFT), new Thing("figurine", "", "a", SOFT), new Thing("goblet", "", "a", FINE));
	private static final List<String> MARKS = List.of("it menaces with spikes of iron", "on it is an image of a mountain", "it is set with rubies", "it is decorated with bone", "on it is an image of a river and a gate", "it is encircled with bands of silver", "");

	private void treasures() {
		List<Nation> makers = of("DWARF", "DWARF", "HUMAN", "ELF");
		Place hoard = beasts.stream().filter(b -> b.race.equals("DRAGON")).findFirst().map(b -> annals.places.get(b.places.getFirst().siteId() - 1)).orElse(null);
		for (int i = 0; i < 18; i++) {
			Nation nation = i < makers.size() ? makers.get(i) : pick(makers);
			Place home = i < makers.size() ? nation.capital() : pick(nation.homes);
			Thing thing = pick(THINGS);
			String material = pick(thing.materials), kind = thing.subtype.isEmpty() ? thing.type : thing.subtype, mark = pick(MARKS);
			int year = between(Math.max(home.founded, 12), YEARS - 1);
			Person maker = home.people.stream().filter(p -> p.birth + 18 <= year && p.isAlive() && !p.job.equals("child")).findFirst().orElse(null);
			if (maker == null) maker = fallen(nation, home, year);
			if (maker.isAlive() && maker.places.isEmpty()) annals.die(maker, null, home, Math.min(YEARS - 1, year + between(0, 20)), "struck", -1);
			Person holder = i < makers.size() ? nation.ruler : null;
			Place kept = holder != null ? null : i == 5 && hoard != null ? hoard : home;
			String article = "aeiou".indexOf(material.charAt(0)) >= 0 ? "an " : "a ";
			annals.treasure(tongue.treasure(), thing.type, thing.subtype, material, article + material + " " + kind + (mark.isEmpty() ? "" : ". " + mark), kept, holder, maker, home, year, null);
		}
		List<Nation> writers = of("DWARF", "HUMAN", "ELF");
		for (int i = 0; i < 12; i++) {
			Nation nation = writers.get(i % writers.size());
			Place home = nation.capital();
			List<Person> able = home.people.stream().filter(p -> p.isAlive() && !p.job.equals("child")).toList();
			Person author = pick(able);
			int year = between(Math.min(YEARS - 1, Math.max(home.founded, author.birth + 20)), YEARS - 1);
			Place fell = nations.stream().flatMap(n -> n.ruins.stream()).skip(i % 2).findFirst().orElse(home);
			WrittenContent text = switch (i % 6) {
				case 0 -> write("The Founding of " + Tongue.title(home.name), "chronicle", author, List.of("serious"), new WrittenContent.Reference("SITE", home.id));
				case 1 -> write("The Last Days of " + Tongue.title(fell.name), "short story", author, List.of("melancholy"), new WrittenContent.Reference("SITE", fell.id));
				case 2 -> write("Of Those Who Rule", "biography", author, List.of("florid"), new WrittenContent.Reference("HISTORICAL_FIGURE", nation.ruler.id));
				case 3 -> write("What Lives in the Dark", "poem", author, List.of("cruel"), new WrittenContent.Reference("HISTORICAL_FIGURE", pick(beasts).id));
				case 4 -> write("A Prayer for " + Tongue.title(nation.gods.getFirst().name), "poem", author, List.of("florid"), new WrittenContent.Reference("HISTORICAL_FIGURE", nation.gods.getFirst().id));
				default -> write("Roads From " + Tongue.title(home.name), "atlas", author, List.of("mechanical"), nation.homes.stream().limit(4).map(h -> new WrittenContent.Reference("SITE", h.id)).toArray(WrittenContent.Reference[]::new));
			};
			annals.note(year, "written content composed", "wc_id", text.id(), "hist_figure_id", author.id, "site_id", home.id, "subregion_id", -1);
			if (i < 6) annals.treasure(tongue.treasure(), "book", "", "calfskin", "a calfskin codex", home, null, author, home, year, text);
		}
	}

	/** Tombs for those who ruled, and for the best known of those who fell. */
	private void graves() {
		for (Nation nation : of("DWARF", "HUMAN")) {
			List<Person> dead = annals.people.stream().filter(p -> !p.isAlive() && p.race.equals(nation.race) && p.groups.stream().anyMatch(g -> g.entityId() == nation.group.id)).toList();
			List<Person> rulers = dead.stream().filter(p -> p.groups.size() == 1 && p.job.equals("standard")).toList();
			List<Person> buried = new ArrayList<>(rulers);
			dead.stream().filter(p -> !rulers.contains(p)).limit(4 - Math.min(3, rulers.size())).forEach(buried::add);
			int tile = buried.isEmpty() ? -1 : next(nation, "hamlet");
			if (tile < 0) continue;
			taken.add(tile);
			Place tomb = annals.place("tomb", tongue.place(nation.race), tile, land.coord(tile), nation.group.id, 2);
			annals.note(2, "created site", "civ_id", nation.group.id, "site_civ_id", -1, "site_id", tomb.id);
			add(nation, tomb, "tomb", null, null, List.of());
			for (Person person : buried) {
				annals.note(person.death, "change hf body state", "hfid", person.id, "body_state", "entombed at site", "site_id", tomb.id, "building_id", 0, "subregion_id", -1, "feature_layer_id", -1, "coords", tomb.at.x() + "," + tomb.at.y());
			}
		}
	}
}
