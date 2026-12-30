package io.github.gwmandrona.dfworlds.ship;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.building.Shipyard;
import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.terrain.Column;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class ShipTest {
	/** Land in the west, sea in the east, and a long island across the way with a strait at its southern end. */
	private static Column coast(int x, int z) {
		boolean island = Math.abs(x - 900) < 60 && z < 500;
		int ground = island ? 66 : x < 0 ? 64 + Math.min(6, -x / 12) : Math.max(40, 62 - x / 5);
		return new Column(ground, ground < 62 ? 62 : Column.DRY, 0, 0, null, "minecraft:plains", ground < 62 ? Column.Feature.OCEAN : Column.Feature.LAND);
	}

	@Test
	void aTownByTheSeaGetsAHarborThatFacesIt() {
		HarborFinder finder = new HarborFinder(ShipTest::coast);
		for (boolean large : new boolean[] {true, false}) {
			Harbor harbor = finder.find(1, -150, 0, 60, large, (x, z) -> false).orElseThrow();
			assertEquals(harbor, finder.find(1, -150, 0, 60, large, (x, z) -> false).orElseThrow(), "not the same twice");
			assertTrue(harbor.worldX(0, 50) > harbor.worldX(0, 0), "it faces the land: " + harbor);
			for (int dz = harbor.fairway(); dz <= harbor.offing()[1]; dz++) assertTrue(coast(harbor.worldX(0, dz), harbor.worldZ(0, dz)).groundY() <= Harbor.DEEP + 1, "too shallow at " + dz + " of " + harbor);
			int[] back = harbor.local(harbor.worldX(5, 17), harbor.worldZ(5, 17));
			assertEquals(List.of(5, 17), List.of(back[0], back[1]));
		}
		assertTrue(finder.find(1, -1500, 0, 60, true, (x, z) -> false).isEmpty(), "a harbor far inland");
		assertTrue(finder.find(1, -150, 0, 60, true, (x, z) -> true).isEmpty(), "a harbor where there is no room");
	}

	@Test
	void shipsFitBesideTheirPier() {
		for (int quarter = 0; quarter < 4; quarter++) {
			for (boolean large : new boolean[] {true, false}) {
				Harbor harbor = new Harbor(1, large, 0, 0, quarter, 0);
				for (ShipKind kind : ShipKind.values()) {
					if (kind == ShipKind.CARRACK && !large) continue;
					assertTrue(harbor.roads(kind)[1] + kind.half < harbor.basinEnd(), kind + " at the pier end");
					double[] berth = harbor.berth(kind, -1);
					assertTrue(Math.abs(berth[0]) + kind.half < harbor.basinHalf() && berth[1] - kind.length / 2.0 > Harbor.EDGE, kind + " at " + berth[0] + " " + berth[1] + " in " + harbor);
				}
			}
		}
	}

	@Test
	void aCourseGoesAroundAnIslandAndIsSmooth() {
		SeaChart chart = new SeaChart(ShipTest::coast, -1000, -1500, 2500, 1500);
		Road way = chart.find(200, 0, 1800, 0).orElseThrow();
		for (double at = 0; at <= way.length(); at += 4) {
			Road.Point p = way.at(at);
			assertTrue(coast(p.x(), p.z()).groundY() <= Harbor.DEEP, "aground at " + p);
		}
		assertTrue(way.length() > 1800, "through the island");
		assertTrue(chart.find(200, 0, -500, 0).isEmpty(), "over land");
		Course course = new Course(way, 90, -90);
		for (double at = 1; at <= course.length(); at++) {
			double[] a = course.at(at - 1), b = course.at(at);
			assertTrue(Math.hypot(a[0] - b[0], a[1] - b[1]) < 1.6, "a jump at " + at);
			float turn = Math.abs((course.yaw(at) - course.yaw(at - 1) + 540) % 360 - 180);
			assertTrue(turn < 12, "turns by " + turn + " at " + at);
		}
	}

	@Test
	void shipsHaveNamesAndHulls() {
		assertTrue(LongStream.range(0, 200).mapToObj(seed -> ShipNames.of(seed, false)).distinct().count() > 90, "few names");
		for (ShipKind kind : ShipKind.values()) assertTrue(Shipyard.draw(kind) != null);
	}
}
