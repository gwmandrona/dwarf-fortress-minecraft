package io.github.gwmandrona.dfworlds.genesis;

import io.github.gwmandrona.dfworlds.curse.Masquerade;
import io.github.gwmandrona.dfworlds.living.Chronicler;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Shield;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.scar.Battle;
import io.github.gwmandrona.dfworlds.scar.Battles;
import java.util.*;
import java.util.function.IntConsumer;

/**
 * Makes a whole new world from a number: its land, the peoples who settle there, and what they lived through. It has the form of a
 * world that Dwarf Fortress exported, so everything else in the mod reads it the same way.
 *
 * <p>The same number gives the same world, as long as {@link #VERSION} is the same. Games keep a copy of theirs, because it
 * would come out differently once anything here, or in {@code living}, has changed.
 */
public final class Genesis {
	/** Goes up by one with every release that makes other worlds than the one before. */
	public static final int VERSION = 2;
	/** Tiles along each side, as in The Realms of Soul. */
	public static final int SIZE = 65;
	/** How many years the history runs on by itself before the player arrives. */
	private static final int LIVED = 25;
	private static final int SEASONS = 4;
	private static final int ATTEMPTS = 20;
	private static final int REMEMBERED = 40;
	/** Says something about a town that a finished world has no place for, or about guilds, which each game sets up for itself. */
	private static final Set<String> PASSING = Set.of(Events.GREW, Events.SHRANK, Events.WALLED, Events.SHORTAGE, Events.RELIEVED, Events.PLENTY, Events.LAND_CLAIMED, Events.LAND_BLIGHTED, Events.LAND_HEALED,
		Events.MARCHED, Events.TURNED_BACK);

	private Genesis() {}

	public static DfWorld make(long seed) { return make(seed, year -> {}); }

	/** Takes a few seconds. @param passing is told which year it is, again and again */
	public static DfWorld make(long seed, IntConsumer passing) {
		RuntimeException last = null;
		for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
			long luck = mix(seed * 31 + attempt);
			try {
				DfWorld world = live(begin(luck, passing), luck, passing);
				String fault = faultOf(world);
				if (fault == null) return world;
				last = new IllegalStateException(fault);
			} catch (NoSuchElementException e) {
				// A land without room for one of the peoples.
				last = e;
			}
		}
		throw new IllegalStateException("No world could be made from the number " + seed, last);
	}

	/** Spreads the numbers out, because Java's dice begin alike for numbers that are close to each other. */
	static long mix(long value) {
		value = (value ^ value >>> 30) * 0xBF58476D1CE4E5B9L;
		value = (value ^ value >>> 27) * 0x94D049BB133111EBL;
		return value ^ value >>> 31;
	}

	/** The world after its first centuries, before its history runs by itself. */
	static DfWorld begin(long seed, IntConsumer passing) {
		Lands land = new Lands(SIZE, mix(seed + 1));
		Tongue tongue = new Tongue(mix(seed + 2));
		DfWorld.Builder world = new DfWorld.Builder();
		world.name = tongue.oldWorld();
		world.englishName = tongue.world();
		world.width = world.height = SIZE;
		world.regions = land.regions(tongue);
		world.landmasses = land.landmasses(tongue);
		world.mountainPeaks = land.peaks(tongue);
		world.rivers = land.rivers(tongue);
		world.undergroundRegions = land.underground();
		Peoples peoples = new Peoples(land, tongue, mix(seed + 3), passing);
		peoples.into(world);
		world.tiles = land.tiles(peoples.roads());
		Masquerade.hide(world, List.of());
		return world.build();
	}

	/** Lets time pass, and writes down the world as it is then. */
	static DfWorld live(DfWorld start, long seed, IntConsumer passing) {
		Chronicler chronicler = new Chronicler(start, List.of(), mix(seed + 4));
		for (int season = 0; season < LIVED * SEASONS; season++) {
			passing.accept(start.currentYear() + season / SEASONS);
			chronicler.pass(Shield.NONE, List.of());
		}
		DfWorld end = chronicler.present().toWorld();
		int first = start.events().stream().mapToInt(HistoricalEvent::id).max().orElse(-1) + 1;
		List<HistoricalEvent> since = end.events().stream().filter(e -> e.id() >= first).toList();
		List<EventCollection> affairs = new ArrayList<>(end.eventCollections());
		int next = affairs.stream().mapToInt(EventCollection::id).max().orElse(-1) + 1;
		// Only the bloodiest have a name and left a field that anyone remembers.
		List<Battle> battles = Battles.since(end, since).stream().sorted(Comparator.comparingInt((Battle b) -> -b.dead()).thenComparingInt(Battle::id)).limit(REMEMBERED).sorted(Comparator.comparingInt(Battle::id)).toList();
		for (Battle battle : battles) affairs.add(record(battle, next++, end));
		DfWorld.Builder world = copy(end);
		world.eventCollections = affairs;
		world.events = end.events().stream().filter(e -> !PASSING.contains(e.type()) && !e.type().startsWith("guild ")).toList();
		return world.build();
	}

	/** A battle that was told as it happened, in the form that history books have. */
	private static EventCollection record(Battle battle, int id, DfWorld world) {
		int war = world.eventCollections().stream().filter(c -> c.type().equals("war") && c.startYear() <= battle.year() && (c.endYear() < 0 || c.endYear() >= battle.year())
			&& Set.of(c.aggressorId(), c.defenderId() == c.aggressorId() ? -2 : c.defenderId()).equals(battle.attacker() == battle.defender() ? Set.of() : Set.of(battle.attacker(), battle.defender())))
			.mapToInt(EventCollection::id).findFirst().orElse(-1);
		List<Integer> events = new ArrayList<>(List.of(battle.id()));
		battle.fallen().forEach(f -> events.add(f.event()));
		List<String> keys = List.of("war_eventcol", "attacking_squad_site", "attacking_squad_number", "attacking_squad_deaths", "defending_squad_number", "defending_squad_deaths", "outcome", "coords");
		int ours = (int) battle.fallen().stream().filter(Battle.Fallen::attacker).count(), theirs = battle.fallen().size() - ours;
		int attackersLost = Math.max(0, battle.attackersLost() - ours), defendersLost = Math.max(0, battle.defendersLost() - theirs);
		List<String> values = List.of(String.valueOf(war), String.valueOf(battle.origin()), String.valueOf(attackersLost * 3 + 20), String.valueOf(attackersLost), String.valueOf(defendersLost * 2 + 10), String.valueOf(defendersLost),
			battle.won() ? "attacker won" : "defender won", battle.tile().x() + "," + battle.tile().y());
		return new EventCollection(id, "battle", battle.name().startsWith("the ") ? battle.name() : "the " + battle.name(), battle.year(), battle.year(), battle.attacker(), battle.defender(), battle.site(), war, events, List.of(), new Fields(keys, values));
	}

	private static DfWorld.Builder copy(DfWorld from) {
		DfWorld.Builder to = new DfWorld.Builder();
		to.name = from.name();
		to.englishName = from.englishName();
		to.width = from.width();
		to.height = from.height();
		to.currentYear = from.currentYear();
		to.tiles = from.tiles();
		to.regions = List.copyOf(from.regions());
		to.undergroundRegions = from.undergroundRegions();
		to.landmasses = from.landmasses();
		to.mountainPeaks = from.mountainPeaks();
		to.rivers = from.rivers();
		to.constructions = List.copyOf(from.constructions());
		to.creatures = List.copyOf(from.creatures());
		to.sites = List.copyOf(from.sites());
		to.entities = List.copyOf(from.entities());
		to.figures = List.copyOf(from.figures());
		to.artifacts = List.copyOf(from.artifacts());
		to.events = List.copyOf(from.events());
		to.eventCollections = List.copyOf(from.eventCollections());
		to.eras = from.eras();
		to.writtenContents = List.copyOf(from.writtenContents());
		return to;
	}

	/** What a player would miss in this world, or null if everything is there. */
	static String faultOf(DfWorld world) {
		for (String race : List.of("DWARF", "HUMAN", "ELF", "GOBLIN")) {
			long homes = world.sites().stream().filter(s -> s.ownerId() >= 0 && world.entity(s.civId()) != null && world.entity(s.civId()).race().equals(race)).count();
			if (homes < 3) return race + " have only " + homes + " settlements left";
		}
		for (String type : List.of("town", "fortress", "lair", "tomb", "vault", "labyrinth", "camp", "tower")) {
			if (world.sites().stream().noneMatch(s -> s.type().equals(type) && (type.equals("lair") || type.equals("tomb") || type.equals("vault") || type.equals("labyrinth") || s.ownerId() >= 0))) return "no " + type;
		}
		return null;
	}
}
