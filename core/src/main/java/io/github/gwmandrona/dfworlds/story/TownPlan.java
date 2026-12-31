package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.building.Depths;
import io.github.gwmandrona.dfworlds.building.Kind;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Region;
import io.github.gwmandrona.dfworlds.building.TradeFloor;
import io.github.gwmandrona.dfworlds.building.Yard;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.*;

/**
 * A street plan for a site. The export names a site's important buildings but not where they stood,
 * so positions are made up here, always the same way for the same site.
 *
 * @param underground true if every plot but the gate is a room carved by {@link Halls}
 * @param radius blocks from the centre to the edge of the outermost plot
 * @param ways its winding streets, or null for a place on a grid: one that players saw before there were any, or one without streets
 */
public record TownPlan(int siteId, SiteFate fate, List<Plot> plots, boolean underground, int radius, Ways ways) {
	public TownPlan(int siteId, SiteFate fate, List<Plot> plots, boolean underground, int radius) { this(siteId, fate, plots, underground, radius, null); }

	/** Distance between plot centres. Leaves a street of at least three blocks between buildings. */
	static final int CELL = 16;
	static final int MAX_WIDTH = 13;
	/** Dwarves live inside the rock in these. Their hillocks are above ground. */
	private static final Set<String> UNDERGROUND = Set.of("fortress", "mountain halls");
	private static final Set<String> TRADING = Set.of("town", "city", "dark fortress", "castle", "fortress", "mountain halls", "forest retreat");

	public enum Use { HOME, HALL, TEMPLE, TAVERN, LIBRARY, TOMB, MARKET, TOWER, DEN, GATE, TENT, FIRE,
		/** Where the people of a large place sell to strangers, and buy from them. */
		TRADE,
		/** The house of a guild. Its {@link Kind} says which craft it is for. */
		GUILD }

	/**
	 * Centre, and size, in blocks from the centre of the site. Width and depth are always odd, so doors line up.
	 *
	 * @param ownerId the figure who lives there or, for a temple, who is worshipped there. Otherwise -1.
	 * @param look    how it is drawn, or null in a town that was first seen before buildings had looks
	 * @param facing  where its door is
	 */
	public record Plot(Use use, String name, int x, int z, int width, int depth, int storeys, int ownerId, Look look, Side facing) {
		public Plot(Use use, String name, int x, int z, int width, int depth, int storeys, int ownerId) { this(use, name, x, z, width, depth, storeys, ownerId, null, Side.SOUTH); }

		/** Blocks from its floor to the ceiling of its highest room. */
		public int height() { return storeys == Layout.ROOM ? use == Use.TRADE ? Depths.TRADING_HALL : Depths.ROOM : storeys * Builder.STOREY; }

		/** Half its size from west to east, however it is turned. */
		public int reachX() { return (facing.dx() == 0 ? width : depth) / 2; }

		/** The same from north to south. */
		public int reachZ() { return (facing.dx() == 0 ? depth : width) / 2; }

		/** From its own coordinates, in which the door is in the south, to those of the site. */
		public int turnX(int dx, int dz) { return switch (facing) { case NORTH -> -dx; case WEST -> -dz; case EAST -> dz; default -> dx; }; }

		public int turnZ(int dx, int dz) { return switch (facing) { case NORTH -> -dz; case WEST -> dx; case EAST -> -dx; default -> dz; }; }

		/** The other way around: from steps east and south of its middle to its own coordinates. */
		public int ownX(int east, int south) { return switch (facing) { case NORTH -> -east; case WEST -> south; case EAST -> -south; default -> east; }; }

		/** True if it takes up the cell around this point. */
		boolean reaches(int cellX, int cellZ) { return Math.abs(cellX - x) <= reachX() && Math.abs(cellZ - z) <= reachZ(); }

		public int ownZ(int east, int south) { return switch (facing) { case NORTH -> -south; case WEST -> -east; case EAST -> east; default -> south; }; }
	}

	/** What lies in a cell where nobody built a house. */
	public record Open(Yard yard, int x, int z) {}

	/** How the buildings of this place are drawn, or null if it keeps those of the first kind. */
	public Look look() { return plots.isEmpty() ? null : plots.getFirst().look(); }

	/** The people that built a site, or the likely one if the export does not say. */
	public static Culture cultureOf(History history, Site site) {
		String race = history.entity(site.civId()).map(Entity::race).orElse("").toUpperCase(Locale.ROOT);
		return switch (race) {
			case "DWARF" -> Culture.DWARF;
			case "ELF" -> Culture.ELF;
			case "GOBLIN" -> Culture.GOBLIN;
			case "HUMAN" -> Culture.HUMAN;
			default -> switch (site.type().toLowerCase(Locale.ROOT)) {
				case "fortress", "mountain halls", "hillocks" -> Culture.DWARF;
				case "forest retreat" -> Culture.ELF;
				case "dark fortress", "dark pits" -> Culture.GOBLIN;
				default -> Culture.HUMAN;
			};
		};
	}

	static Look lookOf(History history, Site site) {
		WorldTile tile = history.world().tile(site.coord().x(), site.coord().y());
		int wealth = switch (site.type().toLowerCase(Locale.ROOT)) {
			case "town", "city", "dark fortress", "castle", "fortress", "mountain halls", "tower" -> 2;
			case "hamlet", "camp" -> 0;
			default -> 1;
		};
		return new Look(cultureOf(history, site), tile == null ? Region.OAK : Region.of(tile.biome()), Kind.HOME, wealth, site.id() * 7919);
	}

	/** Draws a new house for this plot. */
	public static Look lookOf(Look town, Kind kind, int x, int z) { return new Look(town.culture(), town.region(), kind, town.wealth(), town.taste() + x * 1_009 + z * 31); }

	/** The door looks to the middle of the place. */
	static Side inwards(int x, int z) { return x == 0 && z == 0 ? Side.SOUTH : Side.towards(-x, -z); }

	/** True for places large enough for a trading hall of their own. */
	public static boolean hasTradingHall(Site site) { return TRADING.contains(site.type().toLowerCase(Locale.ROOT)); }

	/** A trading hall with its middle here. */
	static Plot tradingHall(Look town, Site site, int x, int z, int storeys, Side facing) {
		return new Plot(Use.TRADE, "The Trading Hall of " + Names.title(site.name()), x, z, TradeFloor.SIZE, TradeFloor.SIZE, storeys, -1, lookOf(town, Kind.TRADING_HALL, x, z), facing);
	}

	public static TownPlan of(History history, Residents residents, Site site) { return of(history, residents, site, true, true); }

	/**
	 * @param trading false for a town that players saw before there were trading halls. Its people can still build one, see {@link Expansion#halls}.
	 * @param winding false for a place that players saw while all streets were straight
	 */
	public static TownPlan of(History history, Residents residents, Site site, boolean trading, boolean winding) {
		Look town = lookOf(history, site);
		SiteFate fate = SiteFate.of(history, site);
		if (fate.kind() == SiteFate.Kind.WILD) {
			String type = site.type().toLowerCase(Locale.ROOT);
			Kind kind = SiteFate.isMysterious(site) || type.equals("shrine") ? Kind.LOST_HALL : type.equals("tomb") || type.equals("vault") ? Kind.BARROW : type.equals("labyrinth") ? Kind.MAZE : Kind.LAIR;
			int size = switch (kind) {
				case LOST_HALL -> type.endsWith("palace") ? 29 : type.endsWith("dungeon") ? 23 : 17;
				case BARROW -> 21;
				case MAZE -> 25;
				default -> 11;
			};
			return new TownPlan(site.id(), fate, List.of(new Plot(Use.DEN, Names.title(site.name()), 0, 0, size, size, 1, -1, lookOf(town, kind, 0, 0), Side.SOUTH)), false, size / 2 + 1);
		}
		if (Outlaws.isCamp(site) || Outlaws.isRefuge(site)) return dressed(camp(history, residents, site, fate), town);
		return new Layout(history, residents, site, fate, town, winding).plan(trading && hasTradingHall(site));
	}

	/** The same plan with tents that have a look. */
	static TownPlan dressed(TownPlan plan, Look town) {
		return new TownPlan(plan.siteId, plan.fate, plan.plots.stream().map(p -> new Plot(p.use(), p.name(), p.x(), p.z(), p.width(), p.depth(), p.storeys(), p.ownerId(),
			lookOf(town, p.use() == Use.FIRE ? Kind.FIRE : Kind.TENT, p.x(), p.z()), Side.SOUTH)).toList(), plan.underground, plan.radius);
	}

	/** Fields, gardens and the like in some of the cells that are free. They never move when a town grows. */
	public List<Open> open() {
		Look town = look();
		if (town == null || underground || plots.stream().anyMatch(p -> p.use() == Use.DEN)) return List.of();
		if (plots.stream().anyMatch(p -> p.use() == Use.FIRE)) {
			return radius < 12 || plots.size() < 4 ? List.of() : List.of(new Open(Yard.SUPPLIES, -7, 8), new Open(Yard.WOODPILE, 7, 8));
		}
		List<Open> open = new ArrayList<>();
		if (ways != null) {
			List<Ways.Box> taken = new ArrayList<>();
			plots.forEach(p -> ways.take(p, taken));
			for (int[] at : ways.fields(2 + plots.size() / 5, Yard.REACH + 2, radius + 4, taken)) open.add(new Open(Yard.of(lookOf(town, Kind.HOME, at[0], at[1])), at[0], at[1]));
			return open;
		}
		int rings = plots.stream().mapToInt(Expansion::ringOf).max().orElse(0);
		for (int x = -rings; x <= rings; x++) {
			for (int z = -rings; z <= rings; z++) {
				int cx = x * CELL, cz = z * CELL;
				Look here = lookOf(town, Kind.HOME, cx, cz);
				if (x == 0 && z == 0 || here.pick(410, 5) > 1 || plots.stream().anyMatch(p -> p.reaches(cx, cz))) continue;
				open.add(new Open(Yard.of(here), cx, cz));
			}
		}
		return open;
	}

	/** A town as it was laid out before buildings had looks. Those that players have seen stay this way. */
	public static TownPlan first(History history, Residents residents, Site site) {
		SiteFate fate = SiteFate.of(history, site);
		Random random = new Random(site.id() * 0x9E3779B97F4A7C15L);
		if (fate.kind() == SiteFate.Kind.WILD) {
			return new TownPlan(site.id(), fate, List.of(new Plot(Use.DEN, Names.title(site.name()), 0, 0, 11, 11, 1, -1)), false, 6);
		}
		if (Outlaws.isCamp(site) || Outlaws.isRefuge(site)) return camp(history, residents, site, fate);
		boolean underground = isUnderground(site);
		List<Plot> plots = new ArrayList<>();
		if (underground) plots.add(new Plot(Use.GATE, "The Gate of " + Names.title(site.name()), 0, 0, 11, 11, 1, -1));
		Iterator<int[]> cells = cells(random, rings(site)).iterator();
		for (Structure s : site.structures()) {
			int[] cell = cells.next();
			Use use = use(s.type());
			int god = use == Use.TEMPLE ? history.gods().of(site, s).map(HistoricalFigure::id).orElse(-1) : -1;
			plots.add(new Plot(use, Names.title(s.name()), cell[0], cell[1], 13, 13, use == Use.TOWER ? 4 : 2, god));
			if (plots.size() > 12 || !cells.hasNext()) break;
		}
		// The game does not list the tower itself, which is where necromancers keep their secrets.
		if (site.type().equalsIgnoreCase("tower") && plots.stream().noneMatch(p -> p.use() == Use.TOWER) && cells.hasNext()) {
			int[] cell = cells.next();
			plots.add(new Plot(Use.TOWER, "The Tower of " + Names.title(site.name()), cell[0], cell[1], 13, 13, 4, -1));
		}
		List<HistoricalFigure> people = residents.of(site.id());
		int homes = homes(site.type()) + Math.min(people.size() / 3, 12);
		for (int i = 0; i < homes && cells.hasNext(); i++) {
			int[] cell = cells.next();
			int owner = i < people.size() ? people.get(i).id() : -1;
			plots.add(new Plot(Use.HOME, owner < 0 ? "" : "Home of " + history.figureName(owner), cell[0], cell[1],
					7 + 2 * random.nextInt(2), 7 + 2 * random.nextInt(3), 1 + random.nextInt(2), owner));
		}
		// Last of all, so that everything else stands where it always did.
		if (fate.kind() == SiteFate.Kind.STANDING && plots.stream().noneMatch(p -> p.use() == Use.TEMPLE)) {
			addShrine(history, site, cells.hasNext() ? cells.next() : null, underground, plots);
		}
		int radius = plots.stream().mapToInt(p -> Math.max(Math.abs(p.x()), Math.abs(p.z())) + MAX_WIDTH / 2).max().orElse(0);
		TownPlan plan = new TownPlan(site.id(), fate, List.copyOf(plots), underground, radius);
		return underground ? new TownPlan(site.id(), fate, plan.plots(), true, Halls.reach(plan)) : plan;
	}

	/** A small one for the god of a place without a temple. It takes a spare house if there is no free cell. */
	private static void addShrine(History history, Site site, int[] free, boolean underground, List<Plot> plots) {
		HistoricalFigure god = history.gods().patron(site).orElse(null);
		if (god == null) return;
		int ring = plots.stream().mapToInt(p -> Math.max(Math.abs(p.x()), Math.abs(p.z()))).max().orElse(0);
		// Another ring would move the outer passages of halls that players may have seen already.
		boolean fits = free != null && !(underground && Math.max(Math.abs(free[0]), Math.abs(free[1])) > ring);
		int spare = plots.size() - 1;
		while (!fits && spare >= 0 && (plots.get(spare).use() != Use.HOME || plots.get(spare).ownerId() >= 0)) spare--;
		if (!fits && spare < 0) return;
		int x = fits ? free[0] : plots.get(spare).x(), z = fits ? free[1] : plots.get(spare).z();
		if (!fits) plots.remove(spare);
		plots.add(new Plot(Use.TEMPLE, "Shrine of " + Names.title(god.name()), x, z, 9, 9, 1, god.id()));
	}

	/** True if people live inside the rock there, behind a gate. */
	public static boolean isUnderground(Site site) {
		return UNDERGROUND.contains(site.type().toLowerCase(Locale.ROOT));
	}

	/** The same plan with its buildings in another state of repair. */
	TownPlan shownAs(SiteFate.Kind kind) {
		return new TownPlan(siteId, new SiteFate(kind, -1, -1), plots, underground, radius, ways);
	}

	/** Tents around a fire. */
	private static TownPlan camp(History history, Residents residents, Site site, SiteFate fate) {
		List<Plot> plots = new ArrayList<>();
		plots.add(new Plot(Use.FIRE, "", 0, 0, 3, 3, 1, -1));
		List<HistoricalFigure> people = residents.of(site.id());
		int[][] spots = {{0, -9}, {9, 0}, {-9, 0}, {9, -9}, {-9, -9}};
		for (int i = 0; i < spots.length; i++) {
			plots.add(new Plot(Use.TENT, "", spots[i][0], spots[i][1], 5, 5, 1, i < people.size() ? people.get(i).id() : -1));
		}
		return new TownPlan(site.id(), fate, List.copyOf(plots), false, 12);
	}

	/** How many rings of plots fit in the site's own bounds. Small sites still get two, to look like a place. */
	static int rings(Site site) {
		if (site.bounds() == null) return 2;
		int chunks = 1 + Math.min(site.bounds().maxX() - site.bounds().minX(), site.bounds().maxY() - site.bounds().minY());
		return Math.clamp((chunks * 16 / 2 - MAX_WIDTH / 2) / CELL, 2, 4);
	}

	/** Free cells around an open square at the centre, nearest first, with neighbours at equal distance shuffled. */
	static List<int[]> cells(Random random, int rings) {
		List<int[]> cells = new ArrayList<>();
		for (int ring = 1; ring <= rings; ring++) {
			List<int[]> thisRing = new ArrayList<>();
			for (int x = -ring; x <= ring; x++) {
				for (int z = -ring; z <= ring; z++) {
					if (Math.max(Math.abs(x), Math.abs(z)) == ring) thisRing.add(new int[] {x * CELL, z * CELL});
				}
			}
			Collections.shuffle(thisRing, random);
			cells.addAll(thisRing);
		}
		return cells;
	}

	static int homes(String type) {
		return switch (type.toLowerCase(Locale.ROOT)) {
			case "town", "city", "dark fortress" -> 28;
			case "fortress", "mountain halls", "forest retreat" -> 16;
			case "hamlet", "hillocks", "dark pits", "castle" -> 8;
			default -> 4;
		};
	}

	static Use use(String type) {
		String t = type == null ? "" : type.toLowerCase(Locale.ROOT).replace('_', ' ');
		if (t.contains("temple") || t.contains("shrine")) return Use.TEMPLE;
		if (t.contains("tavern") || t.contains("inn")) return Use.TAVERN;
		if (t.contains("library")) return Use.LIBRARY;
		if (t.contains("tomb") || t.contains("catacomb") || t.contains("dungeon")) return Use.TOMB;
		if (t.contains("market") || t.contains("counting")) return Use.MARKET;
		if (t.contains("tower") || t.contains("spire")) return Use.TOWER;
		return Use.HALL;
	}
}
