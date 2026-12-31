package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.building.Kind;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.TradeFloor;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.Structure;
import io.github.gwmandrona.dfworlds.story.TownPlan.Plot;
import io.github.gwmandrona.dfworlds.story.TownPlan.Use;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** Lays out a place: large buildings near the square, on two or four cells if there is room, and homes around them. */
final class Layout {
	private static final int CELL = TownPlan.CELL, LARGEST = 12;
	/** Rooms in the rock have this as their number of floors, which no building above has. */
	static final int ROOM = 0;
	/** What strangers do for a living. Most only live there. */
	static final Kind[] TRADES = {Kind.HOME, Kind.FARM, Kind.HOME, Kind.WEAVERY, Kind.FARM, Kind.CARPENTRY, Kind.HOME, Kind.MASONRY, Kind.TANNERY, Kind.KITCHEN, Kind.HOME, Kind.FISHERY};

	private final History history;
	private final Residents residents;
	private final Site site;
	private final SiteFate fate;
	private final Look town;
	private final Random random;
	private final boolean underground;
	private final int rings;
	/** Null if the streets are straight. */
	private final Ways ways;
	private final List<Ways.Box> ground = new ArrayList<>();
	private final List<int[]> free = new ArrayList<>();
	private final Set<List<Integer>> taken = new HashSet<>();
	private final List<Plot> plots = new ArrayList<>();

	Layout(History history, Residents residents, Site site, SiteFate fate, Look town, boolean winding) {
		this.history = history;
		this.residents = residents;
		this.site = site;
		this.fate = fate;
		this.town = town;
		random = new Random(site.id() * 0x9E3779B97F4A7C15L);
		underground = TownPlan.isUnderground(site);
		// The great hall takes up the first ring.
		rings = TownPlan.rings(site) + (underground ? 1 : 0);
		ways = winding ? new Ways(random.nextLong(), TownPlan.rings(site)) : null;
		if (winding && !underground) return;
		for (int[] cell : TownPlan.cells(random, rings)) if (!underground || Math.max(Math.abs(cell[0]), Math.abs(cell[1])) > CELL) free.add(new int[] {cell[0] / CELL, cell[1] / CELL});
	}

	/** @param trading true if it gets a trading hall */
	TownPlan plan(boolean trading) {
		String name = Names.title(site.name());
		if (underground) plots.add(new Plot(Use.GATE, "The Gate of " + name, 0, 0, 13, 13, 3, -1, TownPlan.lookOf(town, Kind.GATE, 0, 0), Side.SOUTH));
		// It lies near the square, so it gets its place before the rest.
		if (trading) spacious(Kind.TRADING_HALL, Use.TRADE, name, -1, TradeFloor.SIZE, TradeFloor.SIZE, underground ? ROOM : 2);
		boolean temple = false;
		for (Structure s : site.structures()) {
			Use use = TownPlan.use(s.type());
			int god = use == Use.TEMPLE ? history.gods().of(site, s).map(HistoricalFigure::id).orElse(-1) : -1;
			landmark(kind(use, s.type()), use, Names.title(s.name()), god, !(use == Use.TEMPLE && temple));
			temple |= use == Use.TEMPLE;
			if (plots.size() > LARGEST || isFull()) break;
		}
		// The game does not list the tower itself, which is where necromancers keep their secrets.
		if (site.type().equalsIgnoreCase("tower") && plots.stream().noneMatch(p -> p.use() == Use.TOWER)) landmark(Kind.TOWER, Use.TOWER, "The Tower of " + name, -1, false);
		// The shrine gets its place before homes fill the rest.
		if (fate.kind() == SiteFate.Kind.STANDING && plots.stream().noneMatch(p -> p.use() == Use.TEMPLE)) {
			history.gods().patron(site).ifPresent(god -> landmark(Kind.SHRINE, Use.TEMPLE, "Shrine of " + Names.title(god.name()), god.id(), false));
		}
		List<HistoricalFigure> people = residents.of(site.id());
		int homes = TownPlan.homes(site.type()) + Math.min(people.size() / 3, 12);
		if (ways != null) ways.branch(underground ? plots.subList(0, 1) : plots);
		Ways.Row row = ways == null || underground ? null : row(ways, town, ground, rings, 2, random);
		for (int i = 0; i < homes; i++) {
			int[] cell = row == null ? next() : null;
			if (row == null && cell == null) break;
			HistoricalFigure owner = i < people.size() ? people.get(i) : null;
			Kind trade = owner == null ? TRADES[random.nextInt(TRADES.length)] : Kind.ofTrade(Goods.tradeOf(owner));
			String title = owner == null ? "" : "Home of " + history.figureName(owner.id());
			int id = owner == null ? -1 : owner.id();
			if (row != null) {
				Plot house = house(row, town, title, id, trade, random);
				if (house == null) break;
				plots.add(house);
				continue;
			}
			int x = cell[0] * CELL, z = cell[1] * CELL;
			plots.add(underground ? new Plot(Use.HOME, title, x, z, 9 + 2 * random.nextInt(2), 9 + 2 * random.nextInt(2), ROOM, id, TownPlan.lookOf(town, trade, x, z), Side.SOUTH) : home(town, title, x, z, id, trade, random));
		}
		int radius = plots.stream().mapToInt(p -> Math.max(Math.abs(p.x()) + p.reachX(), Math.abs(p.z()) + p.reachZ())).max().orElse(0);
		TownPlan plan = new TownPlan(site.id(), fate, List.copyOf(plots), underground, radius);
		if (ways != null) radius = ways.settle(underground ? 0 : radius, underground ? List.of() : plots);
		return new TownPlan(site.id(), fate, plan.plots(), underground, underground ? Halls.reach(plan) : radius, ways);
	}

	/** Houses beside winding streets, as this people builds them. */
	static Ways.Row row(Ways ways, Look town, List<Ways.Box> taken, int rings, int spare, Random random) {
		int back = switch (town.culture()) { case ELF -> 6; case GOBLIN -> 4; case HUMAN -> 3; default -> 2; };
		return ways.new Row(taken, rings, spare, back, town.wealth() == 0 ? 7 : town.wealth() == 1 ? 5 : 2, random);
	}

	/** The next house in this row, or null if there is no room for any. */
	static Plot house(Ways.Row row, Look town, String name, int owner, Kind trade, Random random) {
		Plot size = home(town, name, 0, 1, owner, trade, random);
		Ways.Spot spot = row.next(size.width(), size.depth());
		if (spot == null) return null;
		Plot house = new Plot(Use.HOME, name, spot.x(), spot.z(), size.width(), size.depth(), size.storeys(), owner, TownPlan.lookOf(town, trade, spot.x(), spot.z()), spot.facing());
		row.take(house);
		return house;
	}

	static Plot home(Look town, String name, int x, int z, int owner, Kind trade, Random random) {
		Side in = TownPlan.inwards(x, z);
		// A few doors open to a side street.
		Side facing = random.nextInt(4) > 0 ? in : in.dx() == 0 ? random.nextBoolean() ? Side.EAST : Side.WEST : random.nextBoolean() ? Side.NORTH : Side.SOUTH;
		int width = 9 + 2 * random.nextInt(2), depth = 9 + 2 * random.nextInt(2), luck = random.nextInt(6);
		int storeys = town.wealth() == 0 ? luck < 4 ? 1 : 2 : town.wealth() == 1 ? luck < 2 ? 1 : 2 : luck == 0 ? 1 : luck < 4 ? 2 : 3;
		if (town.culture() == Culture.DWARF) storeys = Math.min(storeys, 2);
		if (town.culture() == Culture.ELF && random.nextInt(3) > 0) depth = width;
		int spareX = width < 11 ? random.nextInt(3) - 1 : 0, spareZ = depth < 11 ? random.nextInt(3) - 1 : 0;
		if (facing.dx() != 0) {
			int other = spareX;
			spareX = spareZ;
			spareZ = other;
		}
		return new Plot(Use.HOME, name, x + spareX, z + spareZ, width, depth, storeys, owner, TownPlan.lookOf(town, trade, x, z), facing);
	}

	private static Kind kind(Use use, String type) {
		String t = type == null ? "" : type.toLowerCase(Locale.ROOT);
		return switch (use) {
			case TEMPLE -> t.contains("shrine") ? Kind.SHRINE : Kind.TEMPLE;
			case TAVERN -> Kind.TAVERN;
			case LIBRARY -> Kind.LIBRARY;
			case TOMB -> Kind.TOMB;
			case MARKET -> Kind.MARKET;
			case TOWER -> Kind.TOWER;
			default -> t.contains("keep") || t.contains("castle") || t.contains("palace") || t.contains("fort") ? Kind.KEEP : t.contains("mead") ? Kind.MEAD_HALL : Kind.GUILDHALL;
		};
	}

	private boolean isFull() { return (ways == null || underground) && free.stream().allMatch(c -> taken.contains(List.of(c[0], c[1]))); }

	private int[] next() {
		for (int[] cell : free) if (taken.add(List.of(cell[0], cell[1]))) return cell;
		return null;
	}

	/** @param large true if it may take up more than one cell */
	private void landmark(Kind kind, Use use, String name, int owner, boolean large) {
		int width = kind == Kind.SHRINE ? 9 : 13, depth = width;
		int storeys = switch (kind) { case SHRINE, TOMB -> 1; case KEEP, TEMPLE -> town.wealth() > 0 ? 3 : 2; case TOWER -> 6; default -> 2; };
		if (underground) {
			int[] cell = next();
			if (cell != null) add(use, name, cell[0] * CELL, cell[1] * CELL, width, depth, ROOM, owner, kind, Side.SOUTH);
			return;
		}
		int[] wide = !large || town.wealth() == 0 || rings < 3 ? null : switch (kind) {
			case TAVERN, LIBRARY, MARKET -> new int[] {29, 13};
			case KEEP -> new int[] {29, 29};
			case TEMPLE -> town.culture() == Culture.ELF ? null : new int[] {25, 29};
			default -> null;
		};
		if (kind == Kind.MEAD_HALL && rings > 2) wide = new int[] {13, 27};
		if (wide != null && spacious(kind, use, name, owner, wide[0], wide[1], storeys)) return;
		if (ways != null) {
			beside(kind, use, name, owner, width, depth, storeys);
			return;
		}
		int[] cell = next();
		if (cell == null) return;
		add(use, name, cell[0] * CELL, cell[1] * CELL, width, depth, storeys, owner, kind, TownPlan.inwards(cell[0], cell[1]));
	}

	/** Beside a winding street, as close to the square as possible. */
	private boolean beside(Kind kind, Use use, String name, int owner, int width, int depth, int storeys) {
		Ways.Spot spot = null;
		for (int more = 0; more <= 2 && spot == null; more++) spot = ways.first(width, depth, rings + more, ground);
		if (spot == null) return false;
		if (use == Use.TRADE) plots.add(TownPlan.tradingHall(town, site, spot.x(), spot.z(), storeys, spot.facing()));
		else add(use, name, spot.x(), spot.z(), width, depth, storeys, owner, kind, spot.facing());
		ways.take(plots.getLast(), ground);
		return true;
	}

	/** The nearest free cells that lie together, without a main street between them. */
	private boolean spacious(Kind kind, Use use, String name, int owner, int width, int depth, int storeys) {
		if (ways != null && !underground) return beside(kind, use, name, owner, width, depth, storeys);
		for (int[] cell : free) {
			for (int turn = 0; turn < 2; turn++) {
				boolean across = turn == 0;
				int wide = (across ? width : depth) > CELL ? 1 : 0, deep = (across ? depth : width) > CELL ? 1 : 0;
				List<List<Integer>> cells = new ArrayList<>();
				for (int x = 0; x <= wide; x++) for (int z = 0; z <= deep; z++) cells.add(List.of(cell[0] + x, cell[1] + z));
				boolean fits = cells.stream().allMatch(c -> !taken.contains(c) && free.stream().anyMatch(f -> f[0] == c.get(0) && f[1] == c.get(1)))
					&& (wide == 0 || cell[0] * (cell[0] + 1) > 0) && (deep == 0 || cell[1] * (cell[1] + 1) > 0);
				if (!fits) continue;
				int x = cell[0] * CELL + wide * CELL / 2, z = cell[1] * CELL + deep * CELL / 2;
				Side facing = across ? z > 0 ? Side.NORTH : Side.SOUTH : x > 0 ? Side.WEST : Side.EAST;
				taken.addAll(cells);
				if (use == Use.TRADE) plots.add(TownPlan.tradingHall(town, site, x, z, storeys, underground ? Side.SOUTH : facing));
				else add(use, name, x, z, width, depth, storeys, owner, kind, facing);
				return true;
			}
		}
		return false;
	}

	private void add(Use use, String name, int x, int z, int width, int depth, int storeys, int owner, Kind kind, Side facing) {
		plots.add(new Plot(use, name, x, z, width, depth, storeys, owner, TownPlan.lookOf(town, kind, x, z), facing));
	}
}
