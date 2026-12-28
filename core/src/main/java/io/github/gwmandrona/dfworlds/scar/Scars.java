package io.github.gwmandrona.dfworlds.scar;

import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Finds out where history left its marks on the land, and looks for a place for each of them. */
public final class Scars {
	/** Where a town is. {@code radius} is how far its houses reach. */
	public record Town(int site, int x, int z, int radius) {}

	/** Added to what a scar is about, so that no two have the same id. */
	private static final int SIEGE = 1_000_000, FIELD = 2_000_000, BEAST = 4_000_000;
	/** From the last house to the middle of a battlefield, with room for a town to grow a little. */
	private static final int OUTSIDE = Scar.LENGTH + 10;
	/** Fewer kills than this do not make a beast famous enough to leave its bones lying. */
	private static final int GREAT = 5;
	/** So many sieges since the export are remembered before one town. */
	private static final int MOST_LATER = 2;
	private static final int STEP = 12, TOO_STEEP = 18, APART = 2 * Scar.LENGTH + 4;

	private final History history;
	private final DfWorld world;
	private final WorldScale scale;
	private final Collection<Town> towns;
	private final SurfaceHeight ground, dry;
	private final List<Scar> scars = new ArrayList<>();

	private Scars(History history, Collection<Town> towns, SurfaceHeight ground, SurfaceHeight dry) {
		this.history = history;
		this.towns = towns;
		this.ground = ground;
		this.dry = dry;
		world = history.world();
		scale = WorldScale.of(world);
	}

	/** Everything that happened before the export. */
	public static List<Scar> exported(History history, Collection<Town> towns, SurfaceHeight ground, SurfaceHeight dry) {
		Scars finder = new Scars(history, towns, ground, dry);
		Map<Integer, List<Battle>> sieges = new LinkedHashMap<>();
		Map<Coord, List<Battle>> fields = new LinkedHashMap<>();
		for (Battle battle : Battles.exported(history.world())) {
			// Where nobody died, there is nothing to see.
			if (battle.dead() == 0) continue;
			if (battle.site() >= 0) sieges.computeIfAbsent(battle.site(), k -> new ArrayList<>()).add(battle);
			else fields.computeIfAbsent(battle.tile(), k -> new ArrayList<>()).add(battle);
		}
		sieges.forEach((site, battles) -> finder.siege(SIEGE + site, battles));
		fields.forEach((tile, battles) -> finder.field(FIELD + battles.getFirst().id(), battles));
		finder.beasts(List.copyOf(history.world().events()), 0);
		return List.copyOf(finder.scars);
	}

	/**
	 * What happened since the export.
	 *
	 * @param since  the events that tell of it, oldest first
	 * @param before those that are there already
	 */
	public static List<Scar> since(History history, List<HistoricalEvent> since, List<Scar> before, Collection<Town> towns, SurfaceHeight ground, SurfaceHeight dry) {
		Scars finder = new Scars(history, towns, ground, dry);
		finder.scars.addAll(before);
		Map<Integer, Battle> battles = new HashMap<>();
		Battles.since(history.world(), since).forEach(b -> battles.put(b.id(), b));
		// One after the other, so that what comes later never moves what is there already.
		for (int i = 0; i < since.size(); i++) {
			Battle battle = battles.get(since.get(i).id());
			if (battle == null) {
				finder.beasts(since.subList(0, i + 1), i);
			} else if (battle.dead() > 0 && !finder.has(FIELD + battle.id())) {
				if (battle.site() < 0) finder.field(FIELD + battle.id(), List.of(battle));
				else if (finder.scars.stream().filter(s -> s.site() == battle.site() && s.id() >= FIELD && s.id() < BEAST).count() < MOST_LATER) finder.siege(FIELD + battle.id(), List.of(battle));
			}
		}
		return List.copyOf(finder.scars.subList(before.size(), finder.scars.size()));
	}

	private boolean has(int id) { return scars.stream().anyMatch(s -> s.id() == id); }

	// --- Battles -----------------------------------------------------------------------------------------------------

	private void siege(int id, List<Battle> battles) {
		Town town = town(battles.getFirst().site());
		if (town == null) return;
		Battle greatest = battles.stream().reduce((a, b) -> b.dead() > a.dead() ? b : a).orElseThrow();
		Site origin = world.site(greatest.origin());
		if (origin == null) origin = nearestOf(greatest.attacker(), town);
		Side from = towards(town, origin, id);
		spotBefore(town, from).ifPresent(at -> scars.add(new Scar(id, town.site(), at.x, at.z, at.side, List.copyOf(battles), -1, battles.getLast().year(), List.of(), false, isFallen(town.site()))));
	}

	private void field(int id, List<Battle> battles) {
		Battle greatest = battles.stream().reduce((a, b) -> b.dead() > a.dead() ? b : a).orElseThrow();
		int tile = scale.blocksPerTile(), x = scale.blockX(greatest.tile().x()) + tile / 2, z = scale.blockZ(greatest.tile().y()) + tile / 2;
		Site origin = world.site(greatest.origin());
		if (greatest.x() != Battle.NOWHERE) {
			x = greatest.x();
			z = greatest.z();
		} else if (greatest.id() >= 0 && world.event(greatest.id()) != null && world.event(greatest.id()).fields().has("won") && origin != null) {
			// The armies of the mod meet on the way to a town.
			x += (int) ((origin.coord().x() - greatest.tile().x()) * tile * 0.4);
			z += (int) ((origin.coord().y() - greatest.tile().y()) * tile * 0.4);
		}
		Side from = towards(new Town(-1, x, z, 0), origin != null ? origin : nearestOf(greatest.attacker(), new Town(-1, x, z, 0)), id);
		Spot best = null;
		int reach = greatest.x() != Battle.NOWHERE ? 1 : 3;
		for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) best = better(best, spot(x + dx * 28, z + dz * 28, from, (Math.abs(dx) + Math.abs(dz)) / 2));
		if (best != null) scars.add(new Scar(id, -1, best.x, best.z, from, List.copyOf(battles), -1, battles.getLast().year(), List.of(), false, false));
	}

	private boolean isFallen(int site) { return SiteFate.of(history, world.site(site)).kind().ruined(); }

	private Site nearestOf(int people, Town to) {
		return world.sites().stream().filter(s -> people >= 0 && s.id() != to.site && (s.civId() == people || s.ownerId() == people))
			.min(Comparator.comparingDouble((Site s) -> Math.hypot(middle(s)[0] - to.x, middle(s)[1] - to.z)).thenComparingInt(Site::id)).orElse(null);
	}

	private int[] middle(Site site) {
		WorldScale.Area area = scale.areaOf(site);
		return new int[] {(area.minX() + area.maxX() + 1) / 2, (area.minZ() + area.maxZ() + 1) / 2};
	}

	private Side towards(Town town, Site origin, int salt) {
		if (origin == null) return Side.values()[2 + Math.floorMod(salt * 31, 4)];
		int[] there = middle(origin);
		return Side.towards(there[0] - town.x, there[1] - town.z);
	}

	private Town town(int site) { return towns.stream().filter(t -> t.site == site).findFirst().orElse(null); }

	// --- Beasts ------------------------------------------------------------------------------------------------------

	/**
	 * One for each place that a beast laid waste, or where one of the great ones died.
	 *
	 * @param from the first event that can bring one about. Those before it only tell of the victims.
	 */
	private void beasts(List<HistoricalEvent> events, int from) {
		// Most deaths are not those of beasts, and there are many of them.
		if (from > 0 && !isRavage(events.get(from)) && !isGreatEnd(events.get(from))) return;
		Map<Integer, HistoricalEvent> ravaged = new LinkedHashMap<>(), slain = new LinkedHashMap<>();
		Map<Integer, List<Battle.Fallen>> killed = new HashMap<>();
		for (int i = 0; i < events.size(); i++) {
			HistoricalEvent e = events.get(i);
			int site = History.id(e, History.SITE);
			if (site < 0) continue;
			if (i >= from && isRavage(e)) ravaged.put(site, e);
			if (!e.isType("hf died")) continue;
			int victim = History.id(e, "hfid", "victim_hf"), slayer = History.id(e, "slayer_hfid", "slayer_hf");
			if (i >= from && isGreatEnd(e)) slain.put(site, e);
			if (world.figure(victim) != null && isGreat(slayer)) killed.computeIfAbsent(site, k -> new ArrayList<>()).add(new Battle.Fallen(victim, e.id(), false, slayer));
		}
		ravaged.forEach((site, e) -> beast(site, History.id(e, "attacker_hfid"), e, killed, events));
		slain.forEach((site, e) -> {
			// Nobody would find the bones of a beast that died in its own lair strange.
			if (!has(BEAST + site) && SiteFate.of(history, world.site(site)).kind() != SiteFate.Kind.WILD) beast(site, History.id(e, "hfid", "victim_hf"), e, killed, events);
		});
	}

	private boolean isRavage(HistoricalEvent e) { return e.isType("hf destroyed site") && isGreat(History.id(e, "attacker_hfid")); }

	private boolean isGreatEnd(HistoricalEvent e) {
		int victim = e.isType("hf died") ? History.id(e, "hfid", "victim_hf") : -1;
		return isGreat(victim) && history.killsBy(victim).size() >= GREAT;
	}

	private boolean isGreat(int figure) {
		HistoricalFigure beast = world.figure(figure);
		return beast != null && Beasts.isBeast(beast) && !beast.fields().has(Beasts.WILD);
	}

	private void beast(int site, int beast, HistoricalEvent event, Map<Integer, List<Battle.Fallen>> killed, List<HistoricalEvent> known) {
		Town town = town(site);
		if (town == null || has(BEAST + site)) return;
		Site lair = world.figure(beast).siteLinks().stream().map(l -> world.site(l.siteId())).filter(s -> s != null && s.id() != site).findFirst()
			.or(() -> history.homeOf(world.figure(beast)).filter(s -> s.id() != site)).orElse(null);
		List<Battle.Fallen> victims = killed.getOrDefault(site, List.of()).stream().filter(f -> f.slayer() == beast).toList();
		boolean slain = known.stream().anyMatch(e -> e.isType("hf died") && History.id(e, "hfid", "victim_hf") == beast && History.id(e, History.SITE) == site);
		spotBefore(town, towards(town, lair, BEAST + site)).ifPresent(at -> scars.add(new Scar(BEAST + site, site, at.x, at.z, at.side, List.of(), beast, event.year(), victims, slain, isFallen(site))));
	}

	// --- Room --------------------------------------------------------------------------------------------------------

	private record Spot(int x, int z, Side side, int flaws) {}

	private static Spot better(Spot one, Spot other) { return one == null || other != null && other.flaws < one.flaws ? other : one; }

	/** Where the enemy came from if there is room, else as near to it as can be. */
	private java.util.Optional<Spot> spotBefore(Town town, Side from) {
		Side[] ways = {from, Side.values()[2 + (from.ordinal() - 2 ^ 2)], Side.values()[2 + (from.ordinal() - 2 ^ 3)], from.opposite()};
		for (Side way : ways) {
			Spot best = null;
			for (int out = 0; out <= 32; out += 16) {
				for (int aside = -48; aside <= 48; aside += 24) {
					int far = town.radius + OUTSIDE + out;
					best = better(best, spot(town.x + way.dx() * far + way.dz() * aside, town.z + way.dz() * far + way.dx() * aside, way, Math.abs(aside) / 24 + out / 16));
				}
			}
			if (best != null) return java.util.Optional.of(best);
		}
		return java.util.Optional.empty();
	}

	/** Null if it is too wet or too steep there, or if something else is in the way. */
	private Spot spot(int x, int z, Side side, int detour) {
		int reachX = side.dx() == 0 ? Scar.WIDTH : Scar.LENGTH, reachZ = side.dx() == 0 ? Scar.LENGTH : Scar.WIDTH;
		if (towns.stream().anyMatch(t -> Math.abs(t.x - x) <= t.radius + reachX + 4 && Math.abs(t.z - z) <= t.radius + reachZ + 4)
			|| scars.stream().anyMatch(s -> Math.max(Math.abs(s.x() - x), Math.abs(s.z() - z)) < APART)) return null;
		int wet = 0, all = 0, lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE, steps = 0;
		for (int dx = -reachX; dx <= reachX; dx += STEP) {
			int before = Integer.MIN_VALUE;
			for (int dz = -reachZ; dz <= reachZ; dz += STEP) {
				int height = ground.at(x + dx, z + dz);
				all++;
				if (dry.at(x + dx, z + dz) > height) {
					wet++;
					// Whatever stands in the middle has to stand on land.
					if (Math.abs(dx) < STEP && Math.abs(dz) < STEP) return null;
					continue;
				}
				lowest = Math.min(lowest, height);
				highest = Math.max(highest, height);
				if (before != Integer.MIN_VALUE) steps += Math.abs(height - before);
				before = height;
			}
		}
		if (wet * 6 > all || highest - lowest > TOO_STEEP) return null;
		return new Spot(x, z, side, detour * 4 + wet * 5 + steps / 3 + (highest - lowest));
	}

	/** The race of whoever fought or lived here, such as "GOBLIN", or an empty string. */
	static String raceOf(History history, int people) { return history.entity(people).map(Entity::race).orElse("").toUpperCase(java.util.Locale.ROOT); }
}
