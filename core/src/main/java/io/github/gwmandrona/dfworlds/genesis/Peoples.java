package io.github.gwmandrona.dfworlds.genesis;

import io.github.gwmandrona.dfworlds.genesis.Annals.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.season.*;
import java.util.*;
import java.util.function.*;
import java.util.stream.IntStream;

/**
 * The first peoples of a new world: where they settle, whom they pray to, who rules them, and who lives in each of their towns,
 * with the wars, beasts and treasures of their first years. What they live through is told by {@link Centuries}, and the last years by {@code living}.
 */
final class Peoples {
	/** For how many years the peoples have been in the world before its history goes on by itself. */
	private static final int FEWEST_YEARS = 200, MOST_YEARS = 300;
	/** A settlement this close to another one would leave no land between them. */
	private static final double APART = 2.2;
	private static final int CAVERN_KINDS = 5, MOST_GRAVES = 8;

	record Trade(String job, String skill) {
	}

	/** One civilization while it spreads. */
	static final class Nation {
		final String race;
		final Group group;
		final int speech;
		final List<Place> homes = new ArrayList<>(), ruins = new ArrayList<>();
		final List<Person> gods = new ArrayList<>();
		final List<Group> faiths = new ArrayList<>();
		/** Those who ruled and are dead now. */
		final List<Person> buried = new ArrayList<>();
		/** Kinds of settlements it is going to found first of all. */
		final Deque<String> plans = new ArrayDeque<>();
		Person ruler;

		Nation(String race, Group group, int speech) {
			this.race = race;
			this.group = group;
			this.speech = speech;
		}

		Place capital() { return homes.getFirst(); }
	}

	static final Map<String, List<Trade>> TRADES = Map.of(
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
	static final Map<String, String[]> RULERS = Map.of("DWARF", new String[] {"king", "queen"}, "HUMAN", new String[] {"lord", "lady"}, "ELF", new String[] {"druid", "druid"},
		"GOBLIN", new String[] {"master", "master"}, "KOBOLD", new String[] {"chief", "chief"});
	static final Map<String, String> LEADERS = Map.of("DWARF", "mayor", "HUMAN", "mayor", "ELF", "acorn elder", "GOBLIN", "overseer", "KOBOLD", "chieftain");

	final int years;
	final Lands land;
	final Tongue tongue;
	final Random dice;
	final Annals annals;
	final List<Nation> nations = new ArrayList<>();
	final Set<Integer> taken = new HashSet<>(), roads = new HashSet<>();
	final List<Person> beasts = new ArrayList<>();
	private final List<Creature> creatures = new ArrayList<>();
	private final Centuries centuries;
	/** Luck of each tile. */
	private final double[] wish;

	/** @param passing is told each year as it begins */
	Peoples(Lands land, Tongue tongue, long seed, IntConsumer passing) {
		this.land = land;
		this.tongue = tongue;
		dice = new Random(seed);
		years = between(FEWEST_YEARS, MOST_YEARS);
		annals = new Annals(dice);
		wish = IntStream.range(0, land.size * land.size).mapToDouble(i -> dice.nextDouble()).toArray();
		creatures();
		settle();
		nations.forEach(this::believe);
		wild();
		centuries = new Centuries(this);
		centuries.pass(passing);
		for (Nation nation : nations) nation.homes.forEach(home -> inhabit(nation, home));
		nations.forEach(this::serve);
		connect();
		outcasts();
		regalia();
		graves();
	}

	Set<Integer> roads() { return roads; }

	void into(DfWorld.Builder world) {
		annals.into(world);
		world.creatures = List.copyOf(creatures);
		world.currentYear = years;
		world.eras = centuries.ages();
	}

	private static List<Trade> trades(String text) {
		String[] words = text.split(" ");
		return IntStream.range(0, words.length / 2).mapToObj(i -> new Trade(words[2 * i].replace('_', ' '), words[2 * i + 1])).toList();
	}

	<T> T pick(List<T> from) { return from.get(dice.nextInt(from.size())); }

	boolean chance(double share) { return dice.nextDouble() < share; }

	/** Both included. */
	int between(int least, int most) { return most <= least ? least : least + dice.nextInt(most - least + 1); }

	// --- Where they live -------------------------------------------------------------------------------------------------

	private boolean isFree(int tile, double apart) {
		return !land.isSea(tile) && !land.lake[tile] && land.peak[tile] == WorldTile.Peak.NONE && taken.stream().noneMatch(t -> land.distance(t, tile) < apart);
	}

	boolean near(int tile, double reach, IntPredicate what) {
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
	int next(Nation nation, String type) {
		int heart = (nation.homes.isEmpty() ? nation.ruins.getLast() : nation.capital()).tile;
		int best = -1;
		double most = -4;
		for (int i = 0; i < wish.length; i++) {
			if (!isFree(i, APART) || land.landmass[i] != land.landmass[heart]) continue;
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

	Place found(Nation nation, String type, int tile, int year) {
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
		for (Nation nation : nations) {
			nation.plans.addAll(switch (nation.race) {
				case "DWARF" -> plan("mountain halls", 1, "hillocks", between(2, 3), "fortress", between(0, 1), "hillocks", between(1, 2));
				case "HUMAN" -> plan("hamlet", between(2, 3), "town", 1, "hamlet", between(2, 3), "town", between(0, 1), "hamlet", between(1, 2));
				case "ELF" -> plan("forest retreat", between(2, 4));
				case "GOBLIN" -> plan("dark pits", between(3, 4));
				default -> plan("cave", between(0, 1));
			});
		}
	}

	private static List<String> plan(Object... kinds) {
		List<String> all = new ArrayList<>();
		for (int i = 0; i < kinds.length; i += 2) all.addAll(Collections.nCopies((Integer) kinds[i + 1], (String) kinds[i]));
		return all;
	}

	static boolean isLarge(Place place) { return Set.of("town", "fortress", "mountain halls", "dark fortress").contains(place.type); }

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
	}

	Person born(Nation nation, int year) {
		Person person = annals.person(tongue.person(nation.speech), nation.race, year);
		if (!nation.gods.isEmpty() && chance(0.75)) annals.link(person, "deity", pick(nation.gods), between(10, 100));
		return person;
	}

	/** Finds someone to share a home with, and has children if they are old enough. @return everyone who joined */
	private List<Person> marry(Nation nation, Person one, Place home) {
		Person other = born(nation, one.birth + between(-5, 5));
		other.sex = 1 - one.sex;
		other.caste = other.sex == HistoricalFigure.MALE ? "MALE" : "FEMALE";
		annals.link(one, "spouse", other, 100);
		annals.link(other, "spouse", one, 100);
		List<Person> family = new ArrayList<>(List.of(other));
		int birth = Math.max(one.birth, other.birth) + between(19, 26), until = Math.min(years - 1, Math.max(one.birth, other.birth) + 42);
		for (int n = between(0, 3); n > 0 && birth <= until; n--, birth += between(2, 6)) {
			Person child = born(nation, birth);
			for (Person parent : List.of(one, other)) {
				annals.link(parent, "child", child, 100);
				annals.link(child, parent.sex == HistoricalFigure.MALE ? "father" : "mother", parent, 100);
			}
			if (years - birth < 18) child.job = "child";
			family.add(child);
		}
		for (Person person : family) if (home != null) moveIn(nation, person, home);
		return family;
	}

	private void moveIn(Nation nation, Person person, Place home) {
		annals.join(person, nation.group, false);
		annals.join(person, home.council, false);
		annals.settle(person, home, "home site building", -1, Math.clamp(person.birth, Math.min(years, home.founded), years));
	}

	private int adultBirth(String race) {
		return years - switch (race) {
			case "HUMAN", "KOBOLD" -> between(20, 48);
			case "DWARF" -> between(22, 110);
			default -> between(22, 140);
		};
	}

	void learn(Nation nation, Person person) {
		if (!person.job.equals("standard")) return;
		// Everybody has something they are good at, and grew better at it with the years.
		Trade trade = pick(TRADES.get(nation.race));
		person.job = trade.job;
		int practice = Math.clamp(years - person.birth - 15, 0, 40);
		person.skills.add(new HistoricalFigure.Skill(trade.skill, 100 * between(8, 20 + practice * 5)));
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
		// Those whom history knows, and then everybody else.
		for (Person person : centuries.livingIn(home)) {
			if (years - person.birth < 18) person.job = "child";
			moveIn(nation, person, home);
		}
		while (home.people.size() < most) {
			Person one = born(nation, adultBirth(nation.race));
			moveIn(nation, one, home);
			if (chance(0.55)) marry(nation, one, home);
		}
		for (Person person : home.people) if (person != nation.ruler) learn(nation, person);
		List<Person> grown = home.people.stream().filter(p -> !p.job.equals("child") && p != nation.ruler).toList();
		Person leader = home.leader;
		if (leader == null) {
			leader = grown.stream().min(Comparator.comparingInt(p -> p.birth)).orElseThrow();
			String title = LEADERS.get(nation.race);
			annals.appoint(leader, home.council, title, title, Math.max(home.founded, years - between(1, 15)));
		}
		for (int i = 0; i < grown.size() / 2; i++) {
			Person one = pick(grown), other = pick(grown);
			if (one == other || one.kin.stream().anyMatch(k -> k.figureId() == other.id) || one.feelings.stream().anyMatch(f -> f.figureId() == other.id)) continue;
			boolean soldiers = one.job.endsWith("man") && other.job.endsWith("man");
			annals.feel(one, other, chance(0.35) ? "jealous_relationship_grudge" : soldiers ? "war_buddy" : "childhood_friend");
		}
		build(nation, home, leader, grown);
	}

	void build(Nation nation, Place home, Person leader, List<Person> grown) {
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

	void add(Nation nation, Place home, String type, Group faith, Person god, List<Person> residents) {
		home.buildings.add(new Structure(home.buildings.size(), type, tongue.house(), nation == null ? "" : tongue.word(nation.speech, 3), faith == null ? -1 : faith.id, god == null ? -1 : god.id,
			residents.stream().map(p -> p.id).toList(), Fields.EMPTY));
	}

	// --- Roads -----------------------------------------------------------------------------------------------------------

	private void connect() {
		List<Place> large = new ArrayList<>();
		for (Nation nation : nations) if (nation.race.equals("DWARF") || nation.race.equals("HUMAN")) {
			nation.homes.stream().filter(Peoples::isLarge).forEach(large::add);
			// Old roads still lead to what is gone.
			nation.ruins.stream().filter(r -> isLarge(r) && centuries.lasted(r) >= 25).forEach(large::add);
		}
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
		if (!roads.containsAll(way)) {
			annals.roads.add(new WorldConstruction(annals.roads.size(), tongue.road(), "road", way.stream().map(land::coord).toList()));
			int year = Math.min(years, Math.max(from.founded, to.founded) + between(1, 20));
			annals.note(year, "created world construction", "civ_id", from.civ, "site_civ_id", -1, "wcid", annals.roads.size() - 1, "master_wcid", -1, "site_id1", from.id, "site_id2", to.id);
		}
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

	Place lair(String type, double apart, IntPredicate rather) {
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
		for (String more : List.of("DRAGON fire,wealth", "HYDRA -", "CYCLOPS -", "ETTIN -", "GIANT -", "MINOTAUR -")) if (chance(0.6)) kinds.add(more.split(" "));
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

	List<Nation> of(String... races) { return nations.stream().filter(n -> List.of(races).contains(n.race)).toList(); }

	// --- Those who live apart --------------------------------------------------------------------------------------------

	private void outcasts() {
		for (int i = between(5, 9); i > 0; i--) {
			Place camp = lair("camp", APART, roads::contains);
			if (camp == null) continue;
			Nation nation = pick(of("HUMAN", "DWARF", "GOBLIN").stream().filter(n -> !n.homes.isEmpty()).toList());
			int year = between(years - 14, years - 2);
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

	WrittenContent write(String title, String type, Person author, List<String> styles, WrittenContent.Reference... about) {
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

	/** Something that is worth a name. @param maker someone who is grown up @param holder null if it stays in the place */
	int forge(Person maker, Place madeAt, Person holder, int year, boolean weapon, Object... more) {
		Thing thing = pick(weapon ? THINGS.subList(0, 4) : THINGS);
		String material = pick(thing.materials), kind = thing.subtype.isEmpty() ? thing.type : thing.subtype, mark = pick(MARKS), article = "aeiou".indexOf(material.charAt(0)) >= 0 ? "an " : "a ";
		return annals.treasure(tongue.treasure(), thing.type, thing.subtype, material, article + material + " " + kind + (mark.isEmpty() ? "" : ". " + mark), holder == null ? madeAt : null, holder, maker, madeAt, year, null, more).id();
	}

	/** What rulers wear today. */
	private void regalia() {
		for (Nation nation : of("DWARF", "HUMAN", "ELF")) {
			if (nation.homes.isEmpty() || nation.ruler == null || !nation.ruler.holds.isEmpty() || chance(0.3)) continue;
			Place seat = nation.capital();
			Person maker = seat.people.stream().filter(p -> p.birth + 18 < years && p != nation.ruler).findFirst().orElse(nation.ruler);
			forge(maker, seat, nation.ruler, between(Math.max(maker.birth + 18, seat.founded), years - 1), false);
		}
	}

	/** Tombs for those who ruled, and for the best known of those who fell. */
	private void graves() {
		for (Nation nation : of("DWARF", "HUMAN")) {
			if (nation.buried.isEmpty() || nation.homes.isEmpty() && chance(0.5)) continue;
			int tile = next(nation, "hamlet");
			if (tile < 0) continue;
			taken.add(tile);
			Place tomb = annals.place("tomb", tongue.place(nation.race), tile, land.coord(tile), nation.group.id, 2);
			annals.note(2, "created site", "civ_id", nation.group.id, "site_civ_id", -1, "site_id", tomb.id);
			add(nation, tomb, "tomb", null, null, List.of());
			for (Person person : nation.buried.subList(0, Math.min(MOST_GRAVES, nation.buried.size()))) {
				annals.note(person.death, "change hf body state", "hfid", person.id, "body_state", "entombed at site", "site_id", tomb.id, "building_id", 0, "subregion_id", -1, "feature_layer_id", -1, "coords", tomb.at.x() + "," + tomb.at.y());
			}
		}
	}

	/** Every order has somebody who leads it today. */
	private void serve(Nation nation) {
		if (nation.homes.isEmpty()) return;
		for (int i = 0; i < nation.faiths.size(); i++) {
			Group faith = nation.faiths.get(i);
			Person god = annals.people.get(faith.worship.getFirst());
			Place seat = nation.homes.stream().filter(h -> h.buildings.stream().anyMatch(b -> b.entityId() == faith.id)).findFirst().orElse(null);
			if (seat == null) continue;
			Person priest = born(nation, adultBirth(nation.race));
			priest.job = "priest";
			moveIn(nation, priest, seat);
			priest.kin.removeIf(k -> k.type().equals("deity"));
			annals.link(priest, "deity", god, 100);
			annals.appoint(priest, faith, "high priest", "high priestess", Math.min(years, priest.birth + 20));
			for (Person person : seat.people) {
				if (person != priest && person.kin.stream().anyMatch(k -> k.type().equals("deity") && k.figureId() == god.id) && chance(0.6)) annals.join(person, faith, false);
			}
		}
	}
}
