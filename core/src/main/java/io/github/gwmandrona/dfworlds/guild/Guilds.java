package io.github.gwmandrona.dfworlds.guild;

import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.*;
import java.util.*;
import java.util.stream.Collectors;

/**
 * The guilds of a world. Those that Dwarf Fortress wrote down come first, and others are made up from its towns, its people and its name.
 * The same export always gives the same ones, so games only save what happened to them since.
 */
public final class Guilds {
	/** Guilds of one craft in a world, houses of one guild, and guilds in one town that show their sign. */
	private static final int MOST = 4, MOST_HOUSES = 5, MOST_IN_TOWN = 2;
	private static final int GROWN_UP = 20;
	private static final Set<String> LARGE = Set.of("town", "city", "castle", "fortress", "mountain halls");
	private static final Map<Craft, List<String>> THINGS = Map.of(
		Craft.ALCHEMISTS, List.of("Vapors", "the Clear Flask", "Seven Salts", "the Green Flame", "the Patient Still", "Quicksilver", "the Amber Drop", "the Silent Kettle", "Bitter Roots", "the Glass Moon"),
		Craft.SMITHS, List.of("the Black Anvil", "the Nine Hammers", "the Red Bar", "the Deep Forge", "Sparks", "the Iron Oath", "the Long Tongs", "the White Heat", "the Quiet Bellows", "the Folded Blade"),
		Craft.HUNTERS, List.of("the Long Trail", "the Broken Antler", "the Grey Feather", "the First Frost", "the Bent Bow", "the Last Wolf", "the Still Wood", "Teeth", "the Cold Camp", "the Red Track"),
		Craft.THIEVES, List.of("the Empty Purse", "the Loose Stone", "the Ninth Hour", "Open Windows", "the Soft Shoe", "the Blind Lantern", "the Lost Key", "Whispers", "the Short Candle", "the Other Door"));
	private static final Map<Craft, List<String>> GROUPS = Map.of(
		Craft.ALCHEMISTS, List.of("the Guild of", "the College of", "the Circle of", "the Table of"),
		Craft.SMITHS, List.of("the Guild of", "the Brotherhood of", "the Company of", "the Hall of"),
		Craft.HUNTERS, List.of("the Guild of", "the Lodge of", "the Company of", "the Order of"),
		Craft.THIEVES, List.of("the Friends of", "the Company of", "the Family of", "the Society of"));
	/** What rivals of one craft hold against each other, and what others do. */
	private static final Map<Craft, List<String>> QUARRELS = Map.of(
		Craft.ALCHEMISTS, List.of("a recipe that both say they found first", "a pupil who took her notes along when she left", "a poisoned well that each blames on the other"),
		Craft.SMITHS, List.of("a sword that broke in a king's hand", "a seam of ore that both had bought", "a hammer that one borrowed and never gave back"),
		Craft.HUNTERS, List.of("a beast that one tracked and the other killed", "a forest where both have hunted forever", "a guide who led a party into a bog"),
		Craft.THIEVES, List.of("a vault that was already empty", "a friend whom somebody sold to the guards", "a map with one corner torn off"));
	private static final List<String> OTHER_QUARRELS = List.of("a wall between their yards", "a wedding that never took place", "smoke, noise and a very old bill");

	private final List<Guild> all;
	private final Map<Integer, Guild> byId = new HashMap<>();

	private Guilds(List<Guild> all) {
		this.all = List.copyOf(all);
		all.forEach(g -> byId.put(g.id(), g));
	}

	public List<Guild> all() { return all; }
	public Optional<Guild> of(int id) { return Optional.ofNullable(byId.get(id)); }

	/** @param history of the export, before anything that happened since */
	public static Guilds of(History history) { return new Maker(history).make(); }

	/** True for places where guilds of this craft have houses. */
	public static boolean suits(History history, Site site, Craft craft) {
		if (!TownPlan.hasTradingHall(site)) return false;
		Culture culture = TownPlan.cultureOf(history, site);
		return switch (culture) {
			case GOBLIN -> false;
			case ELF -> craft == Craft.HUNTERS || craft == Craft.ALCHEMISTS;
			default -> craft != Craft.THIEVES || LARGE.contains(site.type().toLowerCase(Locale.ROOT));
		};
	}

	private static final class Maker {
		/** What is known of a guild before the rest of it is made up. */
		private record Seed(int id, Craft craft, String name, Site seat, List<Integer> members) {}

		private final History history;
		private final Random dice;
		private final List<Site> towns;
		private final Set<String> names = new HashSet<>();
		/** Crafts by town, except for thieves. */
		private final Map<Integer, Set<Craft>> there = new HashMap<>();
		private final Set<Integer> founders = new HashSet<>();

		private Maker(History history) {
			this.history = history;
			dice = new Random(history.world().name().hashCode() * 0x9E3779B97F4A7C15L ^ 0x6775696C64L);
			towns = history.world().sites().stream().filter(s -> TownPlan.hasTradingHall(s) && SiteFate.of(history, s).kind() == SiteFate.Kind.STANDING)
				.sorted(Comparator.comparingInt(Site::id)).toList();
		}

		private Guilds make() {
			List<Seed> seeds = new ArrayList<>();
			for (Craft craft : Craft.values()) seeds.addAll(seeds(craft));
			Map<Integer, List<Integer>> houses = houses(seeds);
			List<Guild> made = new ArrayList<>();
			for (Craft craft : Craft.values()) {
				List<Secret> deck = new ArrayList<>(Secret.of(craft));
				Collections.shuffle(deck, dice);
				int turn = 0;
				for (Seed seed : seeds) {
					if (seed.craft() != craft) continue;
					// The next guild of the craft teaches as much as possible that this one does not.
					int from = turn++ * 3;
					List<Secret> secrets = List.of(deck.get(from % 5), deck.get((from + 1) % 5), deck.get((from + 2) % 5));
					String race = history.entity(seed.seat().civId()).map(Entity::race).orElse("").toUpperCase(Locale.ROOT);
					int year = history.world().currentYear();
					HistoricalFigure founder = founder(seed, race);
					int born = founder == null ? Math.max(1, year - 20 - dice.nextInt(60)) : founder.birthYear() + GROWN_UP;
					int to = founder == null || founder.isAlive() ? year - 1 : founder.deathYear();
					int founded = Math.max(1, born >= to ? to : born + dice.nextInt(Math.min(40, to - born)));
					made.add(new Guild(seed.id(), craft, seed.name(), race, Temper.values()[dice.nextInt(Temper.values().length)], seed.seat().id(), founder == null ? -1 : founder.id(), founded, secrets, -1, "",
						dice.nextInt(1 << 16), houses.get(seed.id()), seed.members()));
				}
			}
			return new Guilds(rivals(made));
		}

		private List<Seed> seeds(Craft craft) {
			List<Site> open = towns.stream().filter(s -> suits(history, s, craft)).toList();
			List<Seed> seeds = new ArrayList<>();
			record Known(Entity guild, Site seat) {}
			Map<Integer, Integer> seats = new HashMap<>();
			// Dwarf Fortress has guilds of its own, and says where their halls are.
			for (HistoricalEvent e : history.world().events()) {
				if (e.isType("created structure") || e.isType("created building")) seats.putIfAbsent(e.fields().firstIntOf("site_civ_id", "site_civ"), e.fields().firstIntOf("site_id", "site"));
			}
			towns.forEach(s -> s.structures().stream().filter(b -> b.entityId() >= 0).forEach(b -> seats.putIfAbsent(b.entityId(), s.id())));
			history.world().entities().stream().filter(e -> e.type().equals("guild") && !e.name().isBlank() && Craft.ofProfession(e.fields().get("profession")) == craft)
				.map(e -> new Known(e, history.site(seats.getOrDefault(e.id(), -1)).orElse(null))).filter(k -> k.seat() != null && towns.contains(k.seat()))
				.sorted(Comparator.comparingInt((Known k) -> -k.guild().memberIds().size()).thenComparingInt(k -> k.guild().id())).forEach(k -> {
					if (seeds.size() >= MOST || seeds.stream().anyMatch(s -> s.seat() == k.seat())) return;
					List<Integer> members = new ArrayList<>(k.guild().assignments().stream().map(Entity.Assignment::figureId).filter(f -> f >= 0).distinct().toList());
					k.guild().memberIds().stream().filter(m -> !members.contains(m)).forEach(members::add);
					names.add(k.guild().name());
					seeds.add(new Seed(k.guild().id(), craft, name(k.guild().name()), k.seat(), List.copyOf(members)));
				});
			int wanted = Math.min(open.size(), Math.clamp(1 + open.size() / 4, 2, MOST));
			while (seeds.size() < wanted) {
				// Far from the others, and rather in a large place.
				Site seat = open.stream().filter(s -> seeds.stream().noneMatch(o -> o.seat() == s)).max(Comparator.comparingDouble((Site s) ->
					Math.min(30, seeds.stream().mapToInt(o -> distance(o.seat(), s)).min().orElse(0)) + (LARGE.contains(s.type().toLowerCase(Locale.ROOT)) ? 12 : 0) + roll(s, craft) * 12)
					.thenComparingInt(s -> -s.id())).orElseThrow();
				seeds.add(new Seed(-2 - craft.ordinal() * MOST - seeds.size(), craft, name(craft), seat, List.of()));
			}
			return seeds;
		}

		/** Luck that a town has with a craft, which does not depend on the others. */
		private double roll(Site site, Craft craft) { return new Random((history.world().name().hashCode() * 31L + site.id() * 8L + craft.ordinal()) * 0x9E3779B97F4A7C15L).nextDouble(); }

		private String name(String exported) { return Names.within(exported); }

		private String name(Craft craft) {
			String name = "";
			for (int i = 0; i < 50 && (name.isEmpty() || !names.add(name)); i++) name = GROUPS.get(craft).get(dice.nextInt(4)) + " " + THINGS.get(craft).get(dice.nextInt(10));
			return name;
		}

		/** Every guild has a house at its seat, and others near it. */
		private Map<Integer, List<Integer>> houses(List<Seed> seeds) {
			Map<Integer, List<Integer>> houses = new HashMap<>();
			for (Seed seed : seeds) {
				houses.put(seed.id(), new ArrayList<>(List.of(seed.seat().id())));
				if (!seed.craft().isSecret()) there.computeIfAbsent(seed.seat().id(), k -> EnumSet.noneOf(Craft.class)).add(seed.craft());
			}
			for (Craft craft : Craft.values()) {
				List<Seed> guilds = seeds.stream().filter(s -> s.craft() == craft).toList();
				towns.stream().filter(s -> suits(history, s, craft) && guilds.stream().noneMatch(g -> g.seat() == s)).sorted(Comparator.comparingDouble(s -> -roll(s, craft))).forEach(town -> {
					Set<Craft> open = there.computeIfAbsent(town.id(), k -> EnumSet.noneOf(Craft.class));
					if (!craft.isSecret() && open.size() >= MOST_IN_TOWN) return;
					guilds.stream().filter(g -> houses.get(g.id()).size() < MOST_HOUSES).min(Comparator.comparingInt((Seed g) -> distance(g.seat(), town)).thenComparingInt(g -> -g.id())).ifPresent(g -> {
						houses.get(g.id()).add(town.id());
						if (!craft.isSecret()) open.add(craft);
					});
				});
			}
			return houses;
		}

		private HistoricalFigure founder(Seed seed, String race) {
			int year = history.world().currentYear();
			List<HistoricalFigure> able = history.world().figures().stream().filter(f -> !f.deity() && !f.force() && !Beasts.isBeast(f) && !f.name().isBlank() && f.race().equalsIgnoreCase(race)
				&& (f.isAlive() ? year : f.deathYear()) - f.birthYear() > GROWN_UP && !founders.contains(f.id())).toList();
			List<HistoricalFigure> own = able.stream().filter(f -> seed.members().contains(f.id())).toList();
			List<HistoricalFigure> skilled = able.stream().filter(f -> Craft.ofProfession(f.associatedType()) == seed.craft()).toList();
			List<HistoricalFigure> near = able.stream().filter(f -> history.homeOf(f).filter(s -> s.id() == seed.seat().id()).isPresent()).toList();
			List<HistoricalFigure> from = !own.isEmpty() ? own : skilled.size() > 2 ? skilled : !near.isEmpty() ? near : able;
			if (from.isEmpty()) return null;
			HistoricalFigure founder = !own.isEmpty() ? own.stream().min(Comparator.comparingInt(HistoricalFigure::birthYear).thenComparingInt(HistoricalFigure::id)).orElseThrow() : from.get(dice.nextInt(from.size()));
			founders.add(founder.id());
			return founder;
		}

		/** The two nearest guilds of a craft are rivals, then the next two. One that is left over quarrels with a neighbour of another craft. */
		private List<Guild> rivals(List<Guild> made) {
			Map<Integer, Guild> now = new LinkedHashMap<>();
			made.forEach(g -> now.put(g.id(), g));
			for (Craft craft : Craft.values()) {
				List<Guild> open = new ArrayList<>(made.stream().filter(g -> g.craft() == craft).toList());
				while (open.size() > 1) {
					Guild one = open.removeFirst();
					Guild two = open.stream().min(Comparator.comparingInt((Guild g) -> distance(site(g), site(one))).thenComparingInt(g -> -g.id())).orElseThrow();
					open.remove(two);
					quarrel(now, one, two, QUARRELS.get(craft));
				}
			}
			for (Guild lone : List.copyOf(now.values())) {
				if (now.get(lone.id()).rival() != -1) continue;
				now.values().stream().filter(g -> g.id() != lone.id() && g.rival() == -1).min(Comparator.comparingInt((Guild g) -> distance(site(g), site(lone))).thenComparingInt(g -> -g.id()))
					.ifPresent(other -> quarrel(now, lone, other, OTHER_QUARRELS));
			}
			return List.copyOf(now.values());
		}

		private void quarrel(Map<Integer, Guild> now, Guild one, Guild two, List<String> reasons) {
			String reason = reasons.get(dice.nextInt(reasons.size()));
			now.put(one.id(), one.against(two.id(), reason));
			now.put(two.id(), two.against(one.id(), reason));
		}

		private Site site(Guild guild) { return history.site(guild.seat()).orElseThrow(); }

		private static int distance(Site a, Site b) { return Math.max(Math.abs(a.coord().x() - b.coord().x()), Math.abs(a.coord().y() - b.coord().y())); }
	}

	/** Those whose craft this is. */
	public List<Guild> of(Craft craft) { return all.stream().filter(g -> g.craft() == craft).collect(Collectors.toList()); }
}
