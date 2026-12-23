package io.github.gwmandrona.dfworlds.travel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.ui.Territory;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TravelTest {
	/** ~ is sea, # mountain, = road, ! evil, and . grassland. */
	private static DfWorld world(String... rows) {
		DfWorld.Builder builder = new DfWorld.Builder();
		builder.width = rows[0].length();
		builder.height = rows.length;
		List<WorldTile> tiles = new ArrayList<>();
		for (int y = 0; y < rows.length; y++) {
			for (int x = 0; x < rows[y].length(); x++) {
				char c = rows[y].charAt(x);
				Biome biome = c == '~' ? Biome.OCEAN_TEMPERATE : c == '#' ? Biome.MOUNTAIN : Biome.GRASSLAND_TEMPERATE;
				tiles.add(new WorldTile(x, y, biome, c == '!' ? 90 : 50, 10, 120, false, false, c == '=', 0, WorldTile.Peak.NONE, 0));
			}
		}
		builder.tiles = tiles;
		return builder.build();
	}

	/** From the middle of one tile to the middle of another. */
	private static Optional<Route> find(DfWorld world, int fromX, int fromY, int toX, int toY, boolean boat) {
		WorldScale scale = WorldScale.of(world);
		return new Pathfinder(world).find(scale.blockX(fromX) + 128, scale.blockZ(fromY) + 128, scale.blockX(toX) + 128, scale.blockZ(toY) + 128, boat);
	}

	@Test
	void goesAroundTheSeaUnlessThereIsABoat() {
		DfWorld world = world(".~.", ".~.", "...");
		Route around = find(world, 0, 0, 2, 0, false).orElseThrow();
		assertTrue(around.length() > 4 * 256, "Too short: " + around);
		assertTrue(around.stops().stream().noneMatch(Route.Stop::afloat));
		Route across = find(world, 0, 0, 2, 0, true).orElseThrow();
		assertEquals(512, across.length(), 0.01);
		assertTrue(across.stops().get(1).afloat());
	}

	@Test
	void anIslandNeedsABoat() {
		DfWorld world = world(".~.", "~~.", "...");
		assertTrue(find(world, 0, 0, 2, 2, false).isEmpty());
		assertTrue(find(world, 0, 0, 2, 2, true).isPresent());
		// Water on both sides of a corner cannot be slipped through.
		assertTrue(find(world(".~", "~."), 0, 0, 1, 1, false).isEmpty());
	}

	@Test
	void prefersRoadsAndAvoidsMountains() {
		Route route = find(world(".###.", ".....", "====="), 0, 0, 4, 0, false).orElseThrow();
		assertTrue(route.stops().stream().noneMatch(s -> s.effort() > s.length() * 1.5), "It climbs: " + route);
		Route road = find(world("....................", "====================", "...................."), 0, 1, 19, 1, false).orElseThrow();
		assertEquals(road.length() * 0.8, road.stops().stream().mapToDouble(Route.Stop::effort).sum(), 0.01);
	}

	@Test
	void timeIsThatOfAWalk() {
		Route route = find(world(".........."), 0, 0, 9, 0, false).orElseThrow();
		assertEquals(9 * 256 / 4.3 * 20, route.ticks(1), 1);
		assertEquals(route.ticks(1) / 2.0, route.ticks(2), 1);
		assertEquals(1, route.shareAt(route.stops().size() - 1), 0.001);
		assertEquals(1 / 9.0, route.shareAt(1), 0.001);
		Route near = find(world("."), 0, 0, 0, 0, false).orElseThrow();
		assertEquals(2, near.stops().size());
		assertEquals(0, near.ticks(1));
	}

	@Test
	void sampleWorldHasItsDangers(@TempDir Path empty) {
		DfWorld world = new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
		History history = new History(world);
		Territory territory = new Territory(history);
		WorldScale scale = WorldScale.of(world);
		Danger calm = new Danger(history, territory, civ -> false), hated = new Danger(history, territory, civ -> true);
		List<Site> towns = world.sites().stream().filter(s -> s.ownerId() >= 0 && !Outlaws.isCamp(s)).toList();
		for (Site from : towns) {
			WorldScale.Area a = scale.areaOf(from);
			assertTrue(SiteFate.of(history, from).kind() != SiteFate.Kind.STANDING || territory.holderAt(a.minX(), a.minZ()).isPresent(), "Nobody rules " + from.name());
			for (Site to : towns) {
				WorldScale.Area b = scale.areaOf(to);
				Route route = new Pathfinder(world).find(a.minX(), a.minZ(), b.minX(), b.minZ(), true).orElseThrow();
				double risk = Danger.total(calm.along(route)), worse = Danger.total(hated.along(route));
				assertTrue(risk >= 0 && risk < 0.9 && worse >= risk, from.name() + " to " + to.name() + ": " + risk + ", " + worse);
			}
		}
		Site camp = world.sites().stream().filter(Outlaws::isCamp).findFirst().orElseThrow();
		WorldScale.Area area = scale.areaOf(camp);
		Route route = new Pathfinder(world).find(area.minX() - 900, area.minZ(), area.minX(), area.minZ(), true).orElseThrow();
		assertTrue(calm.along(route).stream().flatMap(List::stream).anyMatch(p -> p.kind() == Peril.Kind.BANDITS && p.site() == camp.id()));
	}

	@Test
	void evilLandsAreWorse() {
		DfWorld world = world("!!!!!!!!!!", "..........");
		History history = new History(world);
		Danger danger = new Danger(history, new Territory(history), civ -> false);
		Route route = find(world, 0, 0, 9, 0, false).orElseThrow();
		assertTrue(danger.along(route).getFirst().isEmpty());
		assertTrue(danger.along(route).get(1).stream().anyMatch(p -> p.kind() == Peril.Kind.UNDEAD));
		assertTrue(Danger.total(danger.along(route)) > 0.2);
		assertEquals(Danger.Level.SAFE, Danger.levelOf(0));
	}

	@Test
	void timeInWords() {
		assertEquals("less than an hour", Hours.duration(400));
		assertEquals("about 1 hour", Hours.duration(1200));
		assertEquals("about 22 hours", Hours.duration(22_000));
		assertEquals("about a day", Hours.duration(24_000));
		assertEquals("about 1 day and a half", Hours.duration(36_000));
		assertEquals("about 2 and a half days", Hours.duration(60_000));
		assertEquals("at dawn", Hours.partOfDay(72_000));
		assertEquals("at night", Hours.partOfDay(24_000 + 18_000));
	}
}
