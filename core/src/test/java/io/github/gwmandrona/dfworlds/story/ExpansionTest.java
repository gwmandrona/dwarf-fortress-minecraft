package io.github.gwmandrona.dfworlds.story;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.guild.Guild;
import io.github.gwmandrona.dfworlds.living.Present;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Site;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Checks where towns build new houses and walls. */
class ExpansionTest {
	private static DfWorld sample;
	private static History history;

	@BeforeAll
	static void load(@TempDir Path empty) {
		sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
		history = new History(sample);
	}

	private static boolean overlap(TownPlan.Plot a, TownPlan.Plot b) {
		return Math.abs(a.x() - b.x()) <= a.reachX() + b.reachX() + 2 && Math.abs(a.z() - b.z()) <= a.reachZ() + b.reachZ() + 2;
	}

	@Test
	void newHousesStandClearOfTheOldOnes() {
		int towns = 0;
		for (Site site : sample.sites()) {
			TownPlan plan = TownPlan.of(history, new Residents(history), site);
			List<TownPlan.Plot> lots = Expansion.lots(plan, false);
			assertEquals(lots, Expansion.lots(plan, false), "Different each time");
			if (Outlaws.isCamp(site) || plan.fate().kind() == SiteFate.Kind.WILD) {
				assertTrue(lots.isEmpty(), "A lair or camp grows");
				continue;
			}
			towns++;
			assertTrue(lots.size() >= 20, "Only " + lots.size() + " lots in " + site);
			List<TownPlan.Plot> all = new ArrayList<>(lots);
			plan.plots().stream().filter(p -> !plan.underground() || p.use() == TownPlan.Use.GATE).forEach(all::add);
			for (int i = 0; i < all.size(); i++) for (int j = 0; j < i; j++) assertFalse(overlap(all.get(i), all.get(j)), all.get(i) + " and " + all.get(j));
			int homes = (int) plan.plots().stream().filter(p -> p.use() == TownPlan.Use.HOME).count();
			assertEquals(homes, Expansion.homesFor(site, homes, Present.capacity(site) * 3 / 4), "It changes on the day of the export");
			assertTrue(Expansion.homesFor(site, homes, Present.capacity(site) * 3 / 2) > homes + 1);
			assertEquals(0, Expansion.homesFor(site, homes, 0));
		}
		assertTrue(towns > 10);
	}

	@Test
	void guildsFindRoomInEveryTownWhereTheyHavePeople(@TempDir Path empty) {
		ExportLibrary library = new ExportLibrary(empty);
		for (String world : List.of(ExportLibrary.SAMPLE, library.defaultName())) {
			History now = new History(library.load(world));
			Residents residents = new Residents(now);
			for (Guild guild : now.guilds().all()) {
				for (int id : guild.houses()) {
					Site site = now.site(id).orElseThrow();
					TownPlan plan = TownPlan.of(now, residents, site);
					Look look = TownPlan.lookOf(now, site);
					List<TownPlan.Plot> lots = Expansion.guildHouses(plan, look, guild.craft());
					assertEquals(lots, Expansion.guildHouses(plan, look, guild.craft()), "Different each time");
					assertTrue(lots.size() >= 4 && lots.size() <= Expansion.GUILD_LOTS, lots.size() + " places for " + guild.name() + " in " + site);
					for (TownPlan.Plot lot : lots) {
						assertEquals(guild.craft().house(), lot.look().kind());
						for (int x = -lot.reachX(); x <= lot.reachX(); x++) for (int z = -lot.reachZ(); z <= lot.reachZ(); z++) assertFalse(!plan.underground() && Streets.covers(plan, false, lot.x() + x, lot.z() + z, 0), "On a street: " + lot);
						if (!plan.underground()) plan.plots().forEach(p -> assertFalse(Expansion.overlap(p, lot), lot + " stands in " + p));
					}
				}
			}
		}
	}

	@Test
	void housesAtTheEdgeEmptyFirstAndNobodyLosesTheirHome() {
		List<TownPlan.Plot> plots = new ArrayList<>();
		for (int i = 0; i < 6; i++) plots.add(new TownPlan.Plot(i == 0 ? TownPlan.Use.TAVERN : TownPlan.Use.HOME, "", i * 16, 0, 7, 7, 1, i == 1 || i == 2 ? 100 + i : -1));
		assertEquals(List.of(), Expansion.empty(plots, Set.of(101), 5));
		assertEquals(List.of(5, 4), Expansion.empty(plots, Set.of(101), 3));
		assertEquals(List.of(5, 4, 3, 2), Expansion.empty(plots, Set.of(101), 0));
	}

	@Test
	void aWallHasGatesAndNoOtherGaps() {
		for (int rings = 2; rings <= 6; rings++) {
			Map<List<Integer>, Set<Integer>> columns = new HashMap<>();
			for (int stretch = 0; stretch < TownWall.stretches(rings); stretch++) {
				TownWall.build(rings, stretch, false, 5, (x, z) -> 70, (x, z) -> 70, (x, y, z, part) -> {
					if (part != Builder.Part.AIR) assertTrue(columns.computeIfAbsent(List.of(x, z), k -> new HashSet<>()).add(y), "Built twice");
				});
			}
			int reach = TownWall.reach(rings);
			assertEquals(8 * reach, columns.size());
			long open = columns.entrySet().stream().filter(e -> !e.getValue().contains(71) && !e.getValue().contains(72)).count();
			assertEquals(8 * 5, open, "Gaps besides the gates");
			for (int[] gate : TownWall.gates(rings)) assertFalse(columns.get(List.of(gate[0], gate[1])).contains(71));
		}
	}

	@Test
	void everyoneFindsTheGate() {
		int rings = 3, reach = TownWall.reach(rings);
		Set<List<Integer>> open = TownWall.gates(rings).stream().map(g -> List.of(g[0], g[1])).collect(Collectors.toSet());
		assertEquals(8, open.size());
		Random random = new Random(4);
		for (int i = 0; i < 500; i++) {
			int x = random.nextInt(200) - 100, z = random.nextInt(200) - 100;
			// In, and then out again.
			for (int[] goal : new int[][] {{0, 0}, {random.nextInt(60) - 30, 120}}) {
				boolean crossed = false;
				for (int steps = 0; steps < 1000 && (x != goal[0] || z != goal[1]); steps++) {
					int[] way = TownWall.detour(rings, x, z, goal[0], goal[1]);
					if (way == null) way = goal;
					x += Integer.signum(way[0] - x);
					z += Integer.signum(way[1] - z);
					if (Math.max(Math.abs(x), Math.abs(z)) == reach && way != goal) {
						int atX = x, atZ = z;
						crossed = true;
						assertTrue(open.stream().anyMatch(g -> Math.abs(g.get(0) - atX) + Math.abs(g.get(1) - atZ) <= 2), "Walks into the wall at " + x + ", " + z);
					}
				}
				assertEquals(List.of(goal[0], goal[1]), List.of(x, z), "Never arrives");
			}
		}
	}
}
