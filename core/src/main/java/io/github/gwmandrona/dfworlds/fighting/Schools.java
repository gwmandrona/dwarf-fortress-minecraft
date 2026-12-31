package io.github.gwmandrona.dfworlds.fighting;

import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * The styles of a world. They come from the best fighters that its history knows, spread over its peoples, and from its
 * name. The same export always gives the same ones, so games only save what players have learned.
 */
public final class Schools {
	/** Weapons that many fight with have two styles, if the world has enough fighters. */
	private static final List<Weapon> TWICE = List.of(Weapon.SWORD, Weapon.AXE, Weapon.SPEAR, Weapon.BOW, Weapon.SHIELD, Weapon.FISTS, Weapon.HAMMER);
	private static final int GROWN_UP = 18;
	/** Animal people have styles, too, but not most of them. */
	private static final Set<String> PEOPLES = Set.of("DWARF", "HUMAN", "ELF", "GOBLIN");
	/** Experience that a style of the same people already there costs somebody, so that every people gets some. */
	private static final int SHARE = 2500;
	/** What somebody has to know at least, as long as anybody does. */
	private static final int WORTHY = 1500;
	/** For those whose job says that they fight, when the export does not say how well. */
	private static final int BY_TRADE = SkillLevels.experienceFor(5);
	/** World tiles within which a pilgrimage leads. */
	private static final double FAR = 14;

	private final List<School> all;
	/** For places without a history. */
	public static final Schools NONE = new Schools(List.of());

	private final Map<Integer, School> byFounder = new HashMap<>();

	private Schools(List<School> all) {
		this.all = List.copyOf(all);
		all.forEach(school -> byFounder.put(school.founder(), school));
	}

	public List<School> all() {
		return all;
	}

	public Optional<School> of(int founder) {
		return Optional.ofNullable(byFounder.get(founder));
	}

	public List<School> at(int site) {
		return all.stream().filter(school -> school.home() == site).toList();
	}

	/** @param history of the export, before anything that happened since */
	public static Schools of(History history) {
		return new Maker(history).make();
	}

	/** How good somebody is with a weapon, as Dwarf Fortress experience. */
	public static int experience(HistoricalFigure figure, Weapon weapon) {
		int best = 0;
		for (HistoricalFigure.Skill skill : figure.skills()) {
			int place = weapon.learned().indexOf(skill.name());
			if (place >= 0) {
				best = Math.max(best, place == 0 ? skill.totalXp() : skill.totalXp() * 2 / 3);
			}
		}
		String job = figure.associatedType() == null ? "" : figure.associatedType().toLowerCase(Locale.ROOT);
		return best == 0 && job.contains(weapon.title().replace("war ", "").replace("sword", "swords") + "man") ? BY_TRADE : best;
	}

	/**
	 * Who teaches a style now: the founder, or whoever is best with that weapon where it is taught.
	 *
	 * @param people those who are there now and can talk
	 */
	public static Optional<HistoricalFigure> master(School school, List<HistoricalFigure> people, int year) {
		return people.stream().filter(f -> year - f.birthYear() >= GROWN_UP)
			.max(Comparator.comparing((HistoricalFigure f) -> f.id() == school.founder()).thenComparingInt(f -> experience(f, school.weapon()))
				.thenComparingInt(f -> SkillSheet.of(f).level(io.github.gwmandrona.dfworlds.creature.Skill.FIGHTER)).thenComparingInt(f -> -f.id()));
	}

	private static final class Maker {
		private final History history;
		private final Random dice;
		private final List<School> made = new ArrayList<>();
		private final Set<Integer> taken = new HashSet<>();
		private final Set<String> names = new HashSet<>();
		private final Map<String, Integer> byRace = new HashMap<>();
		private final Map<Integer, Integer> bySite = new HashMap<>();
		private final Map<Weapon, List<Move>> given = new HashMap<>();
		private final Map<Weapon, List<Stance>> held = new HashMap<>();

		private Maker(History history) {
			this.history = history;
			dice = new Random(history.world().name().hashCode() * 0x9E3779B97F4A7C15L ^ 0x7374796C6573L);
		}

		private Schools make() {
			List<HistoricalFigure> fighters = history.world().figures().stream()
				.filter(f -> !f.deity() && !f.force() && !Beasts.isBeast(f) && !f.name().isBlank() && (f.isAlive() ? history.world().currentYear() : f.deathYear()) - f.birthYear() >= GROWN_UP).toList();
			Map<Integer, Site> homes = new HashMap<>();
			for (HistoricalFigure fighter : fighters) {
				homeOf(fighter).ifPresent(site -> homes.put(fighter.id(), site));
			}
			List<Weapon> order = new ArrayList<>(List.of(Weapon.values()));
			Collections.shuffle(order, dice);
			order.forEach(weapon -> found(weapon, fighters, homes));
			order.stream().filter(TWICE::contains).forEach(weapon -> found(weapon, fighters, homes));
			return new Schools(rivals(made));
		}

		/** Only settlements, whatever became of them. Nobody teaches in a lair. */
		private Optional<Site> homeOf(HistoricalFigure figure) {
			return history.homeOf(figure).filter(site -> SiteFate.of(history, site).kind() != SiteFate.Kind.WILD);
		}

		private void found(Weapon weapon, List<HistoricalFigure> fighters, Map<Integer, Site> homes) {
			HistoricalFigure founder = fighters.stream().filter(f -> homes.containsKey(f.id()) && !taken.contains(f.id()) && experience(f, weapon) >= WORTHY)
				.max(Comparator.comparingInt((HistoricalFigure f) -> experience(f, weapon) + promise(f, homes.get(f.id())) - SHARE * byRace.getOrDefault(f.race(), 0)
					- 2 * SHARE * bySite.getOrDefault(homes.get(f.id()).id(), 0)).thenComparingInt(f -> -f.id())).orElse(null);
			if (founder == null) {
				return;
			}
			taken.add(founder.id());
			byRace.merge(founder.race(), 1, Integer::sum);
			Site home = homes.get(founder.id());
			bySite.merge(home.id(), 1, Integer::sum);
			List<Move> moves = pick(Move.of(weapon), given.computeIfAbsent(weapon, w -> new ArrayList<>()), 2);
			// The easier one comes first.
			moves.sort(Comparator.comparingInt(Move::cost));
			Stance stance = pick(Stance.of(weapon), held.computeIfAbsent(weapon, w -> new ArrayList<>()), 1).getFirst();
			int last = founder.isAlive() ? history.world().currentYear() : founder.deathYear();
			int year = Math.min(last, founder.birthYear() + GROWN_UP + dice.nextInt(30));
			Site place = journey(founder, home);
			List<Demand> trials = new ArrayList<>(List.of(Demand.DUEL, Demand.HUNT, Demand.HUNT));
			if (place != null) {
				trials.add(Demand.JOURNEY);
				trials.add(Demand.JOURNEY);
			}
			Demand trial = trials.get(dice.nextInt(trials.size()));
			made.add(new School(founder.id(), name(weapon), weapon, moves.get(0), stance, moves.get(1), founder.race(), home.id(), year, tale(founder, weapon, home), -1,
				trial, trial == Demand.DUEL ? Demand.CHAMPIONS : Demand.DUEL, place == null ? -1 : place.id()));
		}

		/** Better those whom players can meet, and of whom there is something to tell. In a camp, nobody lets a stranger come close. */
		private int promise(HistoricalFigure figure, Site home) {
			int kills = history.killsBy(figure.id()).size();
			return (figure.isAlive() ? 2000 : 0) + Math.min(kills, 4) * 1000 + (home.type().equalsIgnoreCase("camp") ? -9000 : 0) + (PEOPLES.contains(figure.race()) ? 3000 : 0);
		}

		/** Takes what no other style for this weapon has, as long as there is something. */
		private <T> List<T> pick(List<T> from, List<T> used, int count) {
			List<T> left = new ArrayList<>(from);
			left.removeAll(used);
			Collections.shuffle(left, dice);
			List<T> old = new ArrayList<>(from);
			old.removeAll(left);
			Collections.shuffle(old, dice);
			left.addAll(old);
			List<T> chosen = new ArrayList<>(left.subList(0, count));
			used.addAll(chosen);
			return chosen;
		}

		/** Where the founder killed somebody, or else some place nearby that is worth the way. */
		private Site journey(HistoricalFigure founder, Site home) {
			List<Site> known = new ArrayList<>();
			for (HistoricalEvent kill : history.killsBy(founder.id())) {
				history.site(History.id(kill, History.SITE)).filter(site -> isWorthTheWay(site, home)).ifPresent(known::add);
			}
			if (!known.isEmpty()) {
				return known.getLast();
			}
			return history.world().sites().stream().filter(site -> isWorthTheWay(site, home) && SiteFate.of(history, site).kind() != SiteFate.Kind.STANDING)
				.min(Comparator.comparingDouble((Site site) -> distance(site, home)).thenComparingInt(Site::id)).orElse(null);
		}

		private static boolean isWorthTheWay(Site site, Site home) {
			return site.id() != home.id() && distance(site, home) <= FAR;
		}

		private static double distance(Site a, Site b) {
			return Math.hypot(a.coord().x() - b.coord().x(), a.coord().y() - b.coord().y());
		}

		private String tale(HistoricalFigure founder, Weapon weapon, Site home) {
			String name = Names.title(founder.name());
			List<HistoricalEvent> kills = history.killsBy(founder.id()).stream().filter(kill -> history.figure(History.id(kill, History.VICTIM)).filter(f -> !f.name().isBlank()).isPresent()).toList();
			if (!kills.isEmpty()) {
				HistoricalEvent kill = kills.stream().filter(k -> Beasts.isBeast(history.figure(History.id(k, History.VICTIM)).orElseThrow())).findFirst().orElse(kills.getLast());
				HistoricalFigure victim = history.figure(History.id(kill, History.VICTIM)).orElseThrow();
				return name + " struck down " + Names.title(victim.name()) + " the " + Names.race(victim) + " with it in the year " + kill.year() + ".";
			}
			List<String> ways = List.of(name + " thought it up alone, in the long winters of " + Names.within(home.name()) + ".",
				name + " lost three fights in a row, and then never again.", name + " learned it from a stranger whose name nobody remembers.",
				name + " made a bet about it in a tavern, and won.", name + " said that it came in a dream, move by move.", name + " took it from the way " + ANIMALS.get(dice.nextInt(ANIMALS.size())) + " fight.",
				name + " taught it to a militia that had only " + weapon.plural() + ", and they held the gate.");
			return ways.get(dice.nextInt(ways.size()));
		}

		private String name(Weapon weapon) {
			List<String> things = THINGS.getOrDefault(weapon, SHARP);
			for (int i = 0; i < 100; i++) {
				String name = "the " + (dice.nextInt(4) == 0 ? NUMBERS.get(dice.nextInt(NUMBERS.size())) + " " + MANY.get(dice.nextInt(MANY.size()))
					: HOW.get(dice.nextInt(HOW.size())) + " " + things.get(dice.nextInt(things.size())));
				if (names.add(name)) {
					return name;
				}
			}
			return "the Style of the " + weapon.title();
		}

		/** Two styles for one weapon never agree. Others look down on whoever teaches closest to them. */
		private List<School> rivals(List<School> schools) {
			return schools.stream().map(school -> {
				School other = schools.stream().filter(s -> s != school && s.weapon() == school.weapon()).findFirst()
					.or(() -> schools.stream().filter(s -> s != school && s.weapon().skill() == school.weapon().skill()).findFirst()).orElse(null);
				if (other == null) {
					return school;
				}
				// Half of the masters would rather see the other one lose.
				boolean settles = school.proof() == Demand.DUEL && other.home() != school.home() && Math.floorMod(school.founder(), 2) == 0;
				return school.with(other.founder(), settles ? Demand.RIVAL : school.proof());
			}).toList();
		}
	}

	private static final List<String> ANIMALS = List.of("herons", "wolverines", "cave crocodiles", "roosters", "giant toads", "badgers", "mantises", "elk");
	private static final List<String> NUMBERS = List.of("Three", "Seven", "Nine", "Twelve", "Hundred");
	private static final List<String> MANY = List.of("Crows", "Gates", "Winters", "Teeth", "Lanterns", "Steps", "Widows", "Rivers", "Embers", "Oaths");
	private static final List<String> HOW = List.of("Falling", "Quiet", "Broken", "Patient", "Hollow", "Crooked", "Burning", "Last", "Blind", "Laughing", "Drowned", "Iron", "Restless", "Kneeling", "Pale", "Bitter");
	private static final List<String> SHARP = List.of("Heron", "Thorn", "Needle", "Reed", "Mirror", "Fang", "Willow", "Serpent", "Door", "Razor");
	private static final List<String> BLUNT = List.of("Anvil", "Mountain", "Bell", "Bull", "Avalanche", "Gavel", "Pillar", "Thunder");
	private static final List<String> FAR_OFF = List.of("Star", "Hawk", "Rain", "Wasp", "Horizon", "Comet", "Swallow", "Whisper");
	private static final Map<Weapon, List<String>> THINGS = Map.of(Weapon.MACE, BLUNT, Weapon.HAMMER, BLUNT, Weapon.FLAIL, BLUNT, Weapon.BOW, FAR_OFF, Weapon.CROSSBOW, FAR_OFF,
		Weapon.SHIELD, List.of("Gate", "Turtle", "Wall", "Threshold", "Tower", "Moon"), Weapon.FISTS, List.of("Bear", "Palm", "Root", "Monk", "Knuckle", "Badger", "Beggar"),
		Weapon.AXE, List.of("Woodsman", "Oak", "Boar", "Headsman", "Hearth", "Wolverine", "Crescent"), Weapon.GREATSWORD, List.of("Tide", "Ox", "Banner", "Storm", "Reaper", "Crescent", "Giant"));
}
