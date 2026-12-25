package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.*;
import java.util.*;

/**
 * A street plan for a site. The export names a site's important buildings but not where they stood,
 * so positions are made up here, always the same way for the same site.
 *
 * @param underground true if every plot but the gate is a room carved by {@link Halls}
 * @param radius blocks from the centre to the edge of the outermost plot
 */
public record TownPlan(int siteId, SiteFate fate, List<Plot> plots, boolean underground, int radius) {
	/** Distance between plot centres. Leaves a street of at least three blocks between buildings. */
	static final int CELL = 16;
	static final int MAX_WIDTH = 13;
	/** Dwarves live inside the rock in these. Their hillocks are above ground. */
	private static final Set<String> UNDERGROUND = Set.of("fortress", "mountain halls");

	public enum Use { HOME, HALL, TEMPLE, TAVERN, LIBRARY, TOMB, MARKET, TOWER, DEN, GATE, TENT, FIRE }

	/**
	 * Centre, and size, in blocks from the centre of the site. Width and depth are always odd, so doors line up.
	 *
	 * @param ownerId the figure who lives there or, for a temple, who is worshipped there. Otherwise -1.
	 */
	public record Plot(Use use, String name, int x, int z, int width, int depth, int storeys, int ownerId) {}

	public static TownPlan of(History history, Residents residents, Site site) {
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
		return new TownPlan(siteId, new SiteFate(kind, -1, -1), plots, underground, radius);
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
	private static int rings(Site site) {
		if (site.bounds() == null) return 2;
		int chunks = 1 + Math.min(site.bounds().maxX() - site.bounds().minX(), site.bounds().maxY() - site.bounds().minY());
		return Math.clamp((chunks * 16 / 2 - MAX_WIDTH / 2) / CELL, 2, 4);
	}

	/** Free cells around an open square at the centre, nearest first, with neighbours at equal distance shuffled. */
	private static List<int[]> cells(Random random, int rings) {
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

	private static int homes(String type) {
		return switch (type.toLowerCase(Locale.ROOT)) {
			case "town", "city", "dark fortress" -> 28;
			case "fortress", "mountain halls", "forest retreat" -> 16;
			case "hamlet", "hillocks", "dark pits", "castle" -> 8;
			default -> 4;
		};
	}

	private static Use use(String type) {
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
