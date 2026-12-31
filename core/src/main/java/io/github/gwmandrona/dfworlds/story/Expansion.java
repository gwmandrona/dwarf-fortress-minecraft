package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Kind;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.TradeFloor;
import io.github.gwmandrona.dfworlds.building.Yard;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.guild.Craft;
import io.github.gwmandrona.dfworlds.living.Present;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.TownPlan.Plot;
import io.github.gwmandrona.dfworlds.story.TownPlan.Use;
import java.util.*;
import java.util.stream.IntStream;

/**
 * Where a town can grow, and how many of its houses are lived in. What stood at the export never moves. New houses go on
 * lots around it, which are always the same for the same site, so a saved game only needs their numbers.
 */
public final class Expansion {
	/** New houses in one town. */
	public static final int MOST = 24;
	/** Rings of plots around what stood at the export, and around the middle at most. */
	private static final int MORE_RINGS = 2, MOST_RINGS = 6;
	private static final int VILLAGE_RINGS = 4;
	/** Houses of a new village once it is as large as others of its kind. */
	public static final int VILLAGE_HOMES = 8;
	/** This lot of a new village is for its tavern. */
	private static final int TAVERN = 4;
	/** Places for the house of one guild at most, half of them for large ones. */
	public static final int GUILD_LOTS = 200;
	private static final int CELL = TownPlan.CELL;
	/** Beside winding streets there would be no end to them otherwise. */
	private static final int MOST_LOTS = 90;

	private Expansion() {}

	/** What the founders of a village put up on the first day: a fire, and tents around it. */
	public static TownPlan village(History history, Site site) {
		List<Plot> plots = List.of(new Plot(Use.TENT, "", -5, -4, 5, 5, 1, -1), new Plot(Use.TENT, "", 5, -4, 5, 5, 1, -1), new Plot(Use.FIRE, "", 0, 0, 3, 3, 1, -1));
		return new TownPlan(site.id(), SiteFate.of(history, site), plots, false, 12);
	}

	/** The same with the looks of its people. @param winding false for one that was founded while all streets were straight */
	public static TownPlan dressedVillage(History history, Site site, boolean winding) {
		TownPlan camp = TownPlan.dressed(village(history, site), TownPlan.lookOf(history, site));
		if (!winding) return camp;
		Ways ways = new Ways(site.id() * 0x9E3779B97F4A7C15L, VILLAGE_RINGS - 2);
		ways.branch(List.of());
		return new TownPlan(camp.siteId(), camp.fate(), camp.plots(), false, camp.radius(), ways);
	}

	/** True if people live there in houses, and could need more of them. */
	private static boolean canGrow(TownPlan plan) {
		return plan.fate().kind() != SiteFate.Kind.WILD && plan.plots().stream().anyMatch(p -> p.use() == Use.HOME);
	}

	/**
	 * Free places for houses on the surface, in the order they are built on.
	 *
	 * @param built the town as it was exported, or the {@link #village} it began as
	 */
	public static List<Plot> lots(TownPlan built, boolean village) {
		if (!village && !canGrow(built)) return List.of();
		Set<List<Integer>> taken = new HashSet<>();
		int rings = VILLAGE_RINGS;
		if (built.underground()) {
			// Only the gate is up there. The place in front of it stays open.
			taken.add(List.of(0, 1));
			rings = Math.min(MOST_RINGS, (built.radius() - TownPlan.MAX_WIDTH / 2) / CELL);
		} else if (!village) {
			built.plots().forEach(p -> cellsOf(p).forEach(taken::add));
			built.open().forEach(o -> taken.add(List.of(o.x() / CELL, o.z() / CELL)));
			rings = Math.min(MOST_RINGS, MORE_RINGS + built.plots().stream().mapToInt(Expansion::ringOf).max().orElse(1));
		}
		Random random = new Random(built.siteId() * 0x9E3779B97F4A7C15L ^ 0x5DEECE66DL);
		if (built.ways() != null) return beside(built, village, rings, random);
		List<Plot> lots = new ArrayList<>();
		for (int ring = 1; ring <= rings; ring++) {
			List<int[]> cells = new ArrayList<>();
			for (int x = -ring; x <= ring; x++) {
				for (int z = -ring; z <= ring; z++) {
					if (Math.max(Math.abs(x), Math.abs(z)) == ring && !taken.contains(List.of(x, z))) cells.add(new int[] {x, z});
				}
			}
			Collections.shuffle(cells, random);
			for (int[] cell : cells) {
				boolean tavern = village && lots.size() == TAVERN;
				if (built.look() != null) {
					lots.add(lot(built, cell[0] * CELL, cell[1] * CELL, tavern, random));
					continue;
				}
				lots.add(new Plot(tavern ? Use.TAVERN : Use.HOME, tavern ? "Tavern" : "", cell[0] * CELL, cell[1] * CELL,
					tavern ? 11 : 7 + 2 * random.nextInt(2), tavern ? 11 : 7 + 2 * random.nextInt(3), tavern ? 1 : 1 + random.nextInt(2), -1));
			}
		}
		return lots;
	}

	private static List<Plot> beside(TownPlan built, boolean village, int rings, Random random) {
		List<Ways.Box> taken = ground(built, true);
		Ways.Row row = Layout.row(built.ways(), built.look(), taken, rings, 0, random);
		List<Plot> lots = new ArrayList<>();
		while (lots.size() < MOST_LOTS) {
			Plot lot;
			if (village && lots.size() == TAVERN) {
				Ways.Spot spot = row.next(13, 13);
				lot = spot == null ? null : new Plot(Use.TAVERN, "Tavern", spot.x(), spot.z(), 13, 13, 2, -1, TownPlan.lookOf(built.look(), Kind.TAVERN, spot.x(), spot.z()), spot.facing());
				if (lot != null) row.take(lot);
			} else {
				lot = Layout.house(row, built.look(), "", -1, Layout.TRADES[random.nextInt(Layout.TRADES.length)], random);
			}
			if (lot == null) break;
			lots.add(lot);
		}
		return lots;
	}

	/** What stands on the surface of a place with winding streets. */
	static List<Ways.Box> ground(TownPlan built, boolean yards) {
		List<Ways.Box> taken = new ArrayList<>();
		built.plots().stream().filter(p -> !built.underground() || p.use() == Use.GATE).forEach(p -> built.ways().take(p, taken));
		if (yards) built.open().forEach(o -> taken.add(new Ways.Box(o.x(), o.z(), Yard.REACH, Yard.REACH)));
		return taken;
	}

	/**
	 * Where a town that was built without a trading hall can put one, the best place first. Always the same for the same
	 * town. Some of these lie on {@link #lots}, so look at what stands there first.
	 *
	 * @param look how the town builds now, which can be another way than it did when it was first seen
	 */
	public static List<Plot> halls(TownPlan built, Site site, Look look) {
		if (!TownPlan.hasTradingHall(site) || !canGrow(built) || built.plots().stream().anyMatch(p -> p.use() == Use.TRADE)) return List.of();
		Set<List<Integer>> taken = new HashSet<>();
		int rings = built.underground() ? MORE_RINGS + 1 : Math.min(MOST_RINGS, MORE_RINGS + built.plots().stream().mapToInt(Expansion::ringOf).max().orElse(1));
		if (built.ways() != null) return built.ways().all(TradeFloor.SIZE, TradeFloor.SIZE, MOST_RINGS, ground(built, false)).stream().map(s -> TownPlan.tradingHall(look, site, s.x(), s.z(), 2, s.facing())).toList();
		if (!built.underground()) built.plots().forEach(p -> cellsOf(p).forEach(taken::add));
		List<Plot> halls = new ArrayList<>();
		for (int x = -rings; x < rings; x++) {
			for (int z = -rings; z < rings; z++) {
				// Not across a main street, and not on the square.
				if (x * (x + 1) == 0 || z * (z + 1) == 0) continue;
				List<List<Integer>> cells = List.of(List.of(x, z), List.of(x + 1, z), List.of(x, z + 1), List.of(x + 1, z + 1));
				int cx = x * CELL + CELL / 2, cz = z * CELL + CELL / 2;
				if (cells.stream().noneMatch(taken::contains)) halls.add(TownPlan.tradingHall(look, site, cx, cz, 2, TownPlan.inwards(cx, cz)));
			}
		}
		halls.sort(Comparator.comparingInt((Plot p) -> Math.max(Math.abs(p.x()), Math.abs(p.z()))).thenComparingInt(p -> Math.abs(p.x()) + Math.abs(p.z())));
		return halls;
	}

	/**
	 * Where the people of a town can put the house of a guild, the best place first. Always the same for the same town. Some of
	 * these lie on {@link #lots} and {@link #halls}, so look at what stands there first.
	 */
	public static List<Plot> guildHouses(TownPlan built, Look look, Craft craft) {
		if (!canGrow(built)) return List.of();
		Set<List<Integer>> taken = new HashSet<>();
		int rings = built.underground() ? MORE_RINGS + 1 : Math.min(MOST_RINGS, MORE_RINGS + built.plots().stream().mapToInt(Expansion::ringOf).max().orElse(1));
		if (built.ways() != null) {
			List<Ways.Box> ground = ground(built, true);
			List<Plot> all = new ArrayList<>();
			if (!craft.isSecret()) built.ways().all(29, 13, rings, ground).stream().limit(GUILD_LOTS / 2).forEach(s -> all.add(guildHouse(look, craft, s.x(), s.z(), 29, s.facing())));
			// Thieves live where nobody looks twice.
			built.ways().all(13, 13, rings, ground).stream().filter(s -> !craft.isSecret() || Math.max(Math.abs(s.x()), Math.abs(s.z())) >= Math.max(2, rings - 2) * CELL - CELL / 2).limit(GUILD_LOTS / 2)
				.forEach(s -> all.add(guildHouse(look, craft, s.x(), s.z(), 13, s.facing())));
			return all;
		}
		if (!built.underground()) {
			built.plots().forEach(p -> cellsOf(p).forEach(taken::add));
			built.open().forEach(o -> taken.add(List.of(o.x() / CELL, o.z() / CELL)));
		}
		List<Plot> large = new ArrayList<>(), small = new ArrayList<>();
		for (int x = -rings; x <= rings; x++) {
			for (int z = -rings; z <= rings; z++) {
				// The main streets stay open.
				if (x == 0 || z == 0 || taken.contains(List.of(x, z))) continue;
				// Thieves live where nobody looks twice.
				if (!craft.isSecret() || Math.max(Math.abs(x), Math.abs(z)) >= Math.max(2, rings - 2)) small.add(guildHouse(look, craft, x * CELL, z * CELL, 13, TownPlan.inwards(x, z)));
				if (craft.isSecret()) continue;
				if (x != -1 && x < rings && !taken.contains(List.of(x + 1, z))) large.add(guildHouse(look, craft, x * CELL + CELL / 2, z * CELL, 29, z < 0 ? Side.SOUTH : Side.NORTH));
				if (z != -1 && z < rings && !taken.contains(List.of(x, z + 1))) large.add(guildHouse(look, craft, x * CELL, z * CELL + CELL / 2, 29, x < 0 ? Side.EAST : Side.WEST));
			}
		}
		Comparator<Plot> nearest = Comparator.comparingInt((Plot p) -> Math.max(Math.abs(p.x()), Math.abs(p.z()))).thenComparingInt(p -> Math.abs(p.x()) + Math.abs(p.z()));
		large.sort(nearest);
		small.sort(nearest);
		List<Plot> all = new ArrayList<>(large.subList(0, Math.min(large.size(), GUILD_LOTS / 2)));
		all.addAll(small.subList(0, Math.min(small.size(), GUILD_LOTS / 2)));
		return all;
	}

	private static Plot guildHouse(Look town, Craft craft, int x, int z, int width, Side facing) {
		// A sign would be too much for some.
		String name = switch (craft) { case ALCHEMISTS -> "Alchemists' hall"; case SMITHS -> "Smiths' hall"; case HUNTERS -> "Hunters' lodge"; case THIEVES -> "Old storehouse"; };
		return new Plot(Use.GUILD, name, x, z, width, 13, 2, -1, TownPlan.lookOf(town, craft.house(), x, z), facing);
	}

	/** True if these two would stand on the same ground, or close enough to touch. */
	public static boolean overlap(Plot a, Plot b) { return Math.abs(a.x() - b.x()) <= a.reachX() + b.reachX() + 1 && Math.abs(a.z() - b.z()) <= a.reachZ() + b.reachZ() + 1; }

	private static Plot lot(TownPlan built, int x, int z, boolean tavern, Random random) {
		if (tavern) return new Plot(Use.TAVERN, "Tavern", x, z, 13, 13, 2, -1, TownPlan.lookOf(built.look(), Kind.TAVERN, x, z), TownPlan.inwards(x, z));
		return Layout.home(built.look(), "", x, z, -1, Layout.TRADES[random.nextInt(Layout.TRADES.length)], random);
	}

	/** Every cell of the street plan that this plot takes up. */
	static List<List<Integer>> cellsOf(Plot plot) {
		List<List<Integer>> cells = new ArrayList<>();
		for (int x = Math.floorDiv(plot.x() - plot.reachX(), CELL); x <= Math.floorDiv(plot.x() + plot.reachX(), CELL) + 1; x++) {
			for (int z = Math.floorDiv(plot.z() - plot.reachZ(), CELL); z <= Math.floorDiv(plot.z() + plot.reachZ(), CELL) + 1; z++) if (plot.reaches(x * CELL, z * CELL)) cells.add(List.of(x, z));
		}
		return cells;
	}

	/** Which ring of plots around the middle this is in, or its outer part if it is in two. A wall around that ring goes around it. */
	public static int ringOf(Plot plot) { return Math.max((Math.max(Math.abs(plot.x()), Math.abs(plot.z())) + CELL / 2) / CELL, (Math.max(Math.abs(plot.x()) + plot.reachX(), Math.abs(plot.z()) + plot.reachZ()) + CELL / 2) / CELL); }

	/**
	 * How many homes this many people live in. At the export, that is all of them.
	 *
	 * @param homes how many stood at the export, or {@link #VILLAGE_HOMES}
	 */
	public static int homesFor(Site site, int homes, int people) {
		if (people <= 0) return 0;
		int usual = Math.max(1, Present.capacity(site) * 3 / 4);
		return Math.clamp(Math.round((float) homes * people / usual), 1, homes + MOST);
	}

	/**
	 * The houses that stand empty when there are too many, those at the edge first. Nobody with a name is without a home.
	 *
	 * @param standing  every building there is now, the oldest first
	 * @param residents those who live there now
	 * @return their places in that list
	 */
	public static List<Integer> empty(List<Plot> standing, Set<Integer> residents, int wanted) {
		List<Integer> homes = new ArrayList<>(IntStream.range(0, standing.size()).filter(i -> standing.get(i).use() == Use.HOME).boxed().toList());
		int spare = homes.size() - wanted;
		if (spare <= 0) return List.of();
		Collections.reverse(homes);
		List<Integer> left = new ArrayList<>(homes.stream().filter(i -> standing.get(i).ownerId() < 0).toList());
		homes.stream().filter(i -> standing.get(i).ownerId() >= 0 && !residents.contains(standing.get(i).ownerId())).forEach(left::add);
		return List.copyOf(left.subList(0, Math.min(spare, left.size())));
	}
}
