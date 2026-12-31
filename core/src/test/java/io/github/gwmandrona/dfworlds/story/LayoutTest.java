package io.github.gwmandrona.dfworlds.story;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.building.Brick;
import io.github.gwmandrona.dfworlds.building.Shape;
import io.github.gwmandrona.dfworlds.building.Stuff;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.Site;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The towns of the sample world as they are laid out today. */
class LayoutTest {
	private static History history;
	private static Residents residents;

	@BeforeAll
	static void load(@TempDir Path empty) {
		history = new History(new ExportLibrary(empty).load(ExportLibrary.SAMPLE));
		residents = new Residents(history);
	}

	private static List<TownPlan> plans() { return history.world().sites().stream().map(site -> TownPlan.of(history, residents, site)).toList(); }

	@Test
	void nothingStandsInTheWayOfAnythingElse() {
		int large = 0;
		for (TownPlan plan : plans()) {
			assertEquals(plan, TownPlan.of(history, residents, history.site(plan.siteId()).orElseThrow()), "Different each time");
			List<TownPlan.Plot> plots = plan.plots();
			for (int i = 0; i < plots.size(); i++) {
				TownPlan.Plot a = plots.get(i);
				assertNotNull(a.look());
				if (a.width() > 13 || a.depth() > 13) large++;
				assertTrue(Math.max(Math.abs(a.x()) + a.reachX(), Math.abs(a.z()) + a.reachZ()) <= plan.radius());
				for (TownPlan.Plot b : plots.subList(0, i)) {
					int gap = Math.max(Math.abs(a.x() - b.x()) - a.reachX() - b.reachX(), Math.abs(a.z() - b.z()) - a.reachZ() - b.reachZ());
					assertTrue(gap > 2 || a.use() == TownPlan.Use.TENT || a.use() == TownPlan.Use.FIRE, a + " and " + b);
				}
				for (TownPlan.Open open : plan.open()) {
					if (a.look().kind().hasWalls()) assertFalse(Math.abs(open.x() - a.x()) <= a.reachX() + 6 && Math.abs(open.z() - a.z()) <= a.reachZ() + 6, open + " and " + a);
				}
			}
		}
		assertTrue(large > 0, "No town has a large building");
	}

	/** New towns have winding streets, and one that was seen before keeps the straight ones it had. */
	@Test
	void streetsWindOnlyInNewTowns() {
		Set<Ways> all = new HashSet<>();
		for (Site site : history.world().sites()) {
			TownPlan plan = TownPlan.of(history, residents, site);
			assertNull(TownPlan.of(history, residents, site, true, false).ways());
			// Strange trees keep this far away, see TerrainInput.
			assertTrue(Streets.reach(plan) <= 120, Streets.reach(plan) + " blocks of streets in " + site);
			if (plan.ways() != null) assertTrue(all.add(plan.ways()), "The same streets twice");
		}
		assertTrue(all.size() >= 5, all.size() + " towns with winding streets");
	}

	@Test
	void largePlacesHaveATradingHall() {
		int halls = 0;
		for (Site site : history.world().sites()) {
			TownPlan plan = TownPlan.of(history, residents, site), old = TownPlan.of(history, residents, site, false, true);
			long here = plan.plots().stream().filter(p -> p.use() == TownPlan.Use.TRADE).count();
			assertTrue(here == 0 || TownPlan.hasTradingHall(site), "A hall in " + site);
			if (plan.fate().kind() == SiteFate.Kind.STANDING && TownPlan.hasTradingHall(site)) {
				assertEquals(1, here, "Halls in " + site);
				halls++;
				List<TownPlan.Plot> places = Expansion.halls(old, site, TownPlan.lookOf(history, site));
				assertFalse(places.isEmpty(), "No room in the old " + site);
				for (TownPlan.Plot place : places) assertTrue(old.plots().stream().noneMatch(p -> !old.underground() && Expansion.overlap(p, place)), place + " in the old " + site);
			}
			assertTrue(old.plots().stream().noneMatch(p -> p.use() == TownPlan.Use.TRADE));
		}
		assertTrue(halls > 3, "Only " + halls + " halls");
	}

	/** Walks from the square, only along what is kept clear, to every door. */
	@Test
	void streetsLeadToEveryDoor() {
		for (TownPlan plan : plans()) {
			if (plan.underground() || plan.plots().stream().anyMatch(p -> !p.look().kind().hasWalls())) continue;
			Set<List<Integer>> seen = new HashSet<>();
			ArrayDeque<List<Integer>> next = new ArrayDeque<>(List.of(List.of(0, 0)));
			while (!next.isEmpty()) {
				List<Integer> at = next.poll();
				int x = at.get(0), z = at.get(1);
				boolean wall = plan.plots().stream().anyMatch(p -> Math.abs(x - p.x()) <= p.reachX() && Math.abs(z - p.z()) <= p.reachZ());
				if (wall || !Streets.covers(plan, false, x, z, 0) || !seen.add(at)) continue;
				next.addAll(List.of(List.of(x + 1, z), List.of(x - 1, z), List.of(x, z + 1), List.of(x, z - 1)));
			}
			for (TownPlan.Plot p : plan.plots()) {
				int out = p.depth() / 2 + 1;
				assertTrue(seen.contains(List.of(p.x() + p.turnX(0, out), p.z() + p.turnZ(0, out))), "No street to " + p);
			}
		}
	}

	@Test
	void newHousesFindRoom() {
		for (TownPlan plan : plans()) {
			List<TownPlan.Plot> lots = Expansion.lots(plan, false);
			assertEquals(lots, Expansion.lots(plan, false));
			for (TownPlan.Plot lot : lots) {
				assertNotNull(lot.look());
				if (!plan.underground()) for (TownPlan.Plot p : plan.plots()) {
					assertFalse(Math.abs(lot.x() - p.x()) <= lot.reachX() + p.reachX() + 2 && Math.abs(lot.z() - p.z()) <= lot.reachZ() + p.reachZ() + 2, lot + " and " + p);
				}
			}
		}
	}

	@Test
	void everyRoomOfAMountainCanBeReached() {
		int halls = 0;
		for (TownPlan plan : plans()) {
			if (!plan.underground()) continue;
			halls++;
			for (SiteFate.Kind fate : List.of(SiteFate.Kind.STANDING, SiteFate.Kind.ABANDONED, SiteFate.Kind.RAVAGED)) {
				int drop = 26;
				Map<List<Integer>, Boolean> open = new HashMap<>();
				Halls.draw(plan.shownAs(fate), drop, -1000, -1000, 1000, 1000, new Halls.Sinks(section -> (x, y, z, part) -> open.put(List.of(x, y, z), part == Builder.Part.AIR), section -> (x, y, z, brick) -> {
					open.put(List.of(x, y, z), isOpen(brick));
					if (brick.shape() == Shape.DOOR) open.put(List.of(x, y + 1, z), true);
				}));
				Set<List<Integer>> seen = walk(open, List.of(-2, drop + 1, -2), drop);
				for (TownPlan.Plot plot : plan.plots()) {
					if (plot.use() != TownPlan.Use.GATE) assertTrue(seen.contains(List.of(plot.x(), 1, plot.z())), fate + ": no way to " + plot);
				}
				assertTrue(open.keySet().stream().allMatch(b -> Math.max(Math.abs(b.get(0)), Math.abs(b.get(2))) <= plan.radius()));
			}
		}
		assertTrue(halls > 0);
	}

	private static boolean isOpen(Brick brick) { return brick.isAir() || brick.shape() == Shape.DOOR || brick.stuff() == Stuff.BANNER || brick.stuff() == Stuff.COBWEB; }

	private static Set<List<Integer>> walk(Map<List<Integer>, Boolean> open, List<Integer> start, int drop) {
		Set<List<Integer>> seen = new HashSet<>();
		ArrayDeque<List<Integer>> next = new ArrayDeque<>(List.of(start));
		while (!next.isEmpty()) {
			List<Integer> at = next.poll();
			if (!seen.add(at)) continue;
			for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) for (int up = -1; up <= 1; up++) {
				int x = at.get(0) + d[0], y = at.get(1) + up, z = at.get(2) + d[1];
				if (is(open, x, y, z, drop) && is(open, x, y + 1, z, drop) && !is(open, x, y - 1, z, drop)
					&& (up == 0 || is(open, up > 0 ? at.get(0) : x, at.get(1) + (up > 0 ? 2 : 1), up > 0 ? at.get(2) : z, drop))) next.add(List.of(x, y, z));
			}
		}
		return seen;
	}

	private static boolean is(Map<List<Integer>, Boolean> open, int x, int y, int z, int drop) { return open.getOrDefault(List.of(x, y, z), y > drop && Math.max(Math.abs(x), Math.abs(z)) <= 3); }
}
