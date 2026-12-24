package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.River;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.UndergroundRegion;
import io.github.gwmandrona.dfworlds.model.WorldConstruction;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import java.util.ArrayList;
import java.util.List;

/**
 * A made-up Small world with the same values per tile as a real world_map.csv: an island with a mountain range, a
 * volcano, a lake, rivers that run downhill, cold in the north and hot in the south.
 */
public final class SyntheticWorld {
	static final int SIZE = 65;
	static final Coord VOLCANO = new Coord(46, 22);
	static final Coord TOWN = new Coord(24, 40);

	private SyntheticWorld() {
	}

	public static DfWorld create() {
		return create(false);
	}

	/** The same world, with rivers that carry far more water the lower they get. */
	static DfWorld withGreatRivers() {
		return create(true);
	}

	private static DfWorld create(boolean greatRivers) {
		Noise noise = new Noise(77);
		int n = SIZE * SIZE;
		int[] elevation = new int[n];
		boolean[] lake = new boolean[n];
		int[] rivers = new int[n];
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				double dx = (x - 32) / 32.0;
				double dy = (y - 32) / 32.0;
				double shore = 1.05 - Math.sqrt(dx * dx + dy * dy) * 1.25 + 0.55 * noise.fbm(x / 14.0, y / 14.0, 4);
				double range = Math.max(0, 1 - Math.abs(x - 38 - 7 * noise.at(y / 15.0, 3)) / 6.5) * Math.max(0, 1 - Math.abs(y - 28) / 24.0);
				double e = shore < 0.25 ? 100 * shore / 0.25 : 100 + 48 * Math.min(1, (shore - 0.25) * 0.9);
				if (shore > 0.3) {
					e += 190 * Math.pow(range, 1.2) + 5 * noise.at(x / 3.0, y / 3.0);
				}
				elevation[y * SIZE + x] = (int) Math.clamp(shore >= 0.25 ? Math.max(e, 100) : Math.min(e, 99), 0, 400);
			}
		}
		for (int y = 42; y <= 44; y++) {
			for (int x = 34; x <= 37; x++) {
				lake[y * SIZE + x] = true;
				elevation[y * SIZE + x] = 104;
			}
		}
		elevation[index(VOLCANO)] = Math.max(elevation[index(VOLCANO)], 190);

		for (int start = 0; start < n; start++) {
			if (elevation[start] > 165 && noise.random(start, 5, 5) < 0.16) {
				runDownhill(elevation, rivers, start);
			}
		}

		List<Coord> road = new ArrayList<>();
		for (int x = TOWN.x(); x <= 33; x++) {
			road.add(new Coord(x, TOWN.y() + (x - TOWN.x()) / 3));
		}

		List<WorldTile> tiles = new ArrayList<>();
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				int i = y * SIZE + x;
				boolean volcano = x == VOLCANO.x() && y == VOLCANO.y();
				WorldTile.Peak peak = volcano ? WorldTile.Peak.VOLCANO
					: elevation[i] > 270 && noise.random(x, y, 9) < 0.3 ? WorldTile.Peak.MOUNTAIN : WorldTile.Peak.NONE;
				tiles.add(new WorldTile(x, y, biome(noise, x, y, elevation[i], lake[i]),
					percent(noise.fbm(x / 9.0, y / 9.0 + 200, 2)), percent(noise.fbm(x / 9.0 + 200, y / 9.0, 2)),
					elevation[i], lake[i], rivers[i] != 0, road.contains(new Coord(x, y)),
					volcano ? 100 : percent(noise.at(x / 10.0, y / 10.0 + 500)), peak, rivers[i]));
			}
		}

		List<UndergroundRegion> caverns = new ArrayList<>();
		for (int depth = 1; depth <= 3; depth++) {
			List<Coord> covered = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				// Layer 1 leaves out the western columns, so a test can see the edge.
				if (depth > 1 || i % SIZE >= 20) {
					covered.add(new Coord(i % SIZE, i / SIZE));
				}
			}
			caverns.add(new UndergroundRegion(depth, "cavern", depth, covered));
		}

		DfWorld.Builder world = new DfWorld.Builder();
		world.name = "Synthetic";
		world.width = SIZE;
		world.height = SIZE;
		world.tiles = tiles;
		world.undergroundRegions = caverns;
		world.constructions = List.of(new WorldConstruction(1, "Test road", "road", road));
		world.sites = List.of(new Site(1, "town", "Testtown", TOWN,
			new Site.Bounds(TOWN.x() * 16 + 4, TOWN.y() * 16 + 4, TOWN.x() * 16 + 11, TOWN.y() * 16 + 11), -1, -1, List.of(), null));
		if (greatRivers) {
			List<River.Point> points = new ArrayList<>();
			for (int i = 0; i < n; i++) {
				if (rivers[i] != 0) {
					int flow = (int) Math.clamp(40000 * (1 - (elevation[i] - 100) / 90.0), 500, 40000);
					points.add(new River.Point(i % SIZE, i / SIZE, flow, 8, elevation[i]));
				}
			}
			world.rivers = List.of(new River("All rivers", points, null));
		}
		return world.build();
	}

	private static int index(Coord c) {
		return c.y() * SIZE + c.x();
	}

	private static int percent(double noise) {
		return (int) Math.clamp(50 + 75 * noise, 0, 100);
	}

	private static void runDownhill(int[] elevation, int[] rivers, int start) {
		int[] dirs = {WorldTile.RIVER_NORTH, WorldTile.RIVER_SOUTH, WorldTile.RIVER_WEST, WorldTile.RIVER_EAST};
		int[] steps = {-SIZE, SIZE, -1, 1};
		int i = start;
		boolean[] visited = new boolean[elevation.length];
		while (elevation[i] >= 100) {
			visited[i] = true;
			int best = -1;
			for (int k = 0; k < 4; k++) {
				int j = i + steps[k];
				if (!visited[j] && (best < 0 || elevation[j] < elevation[i + steps[best]])) {
					best = k;
				}
			}
			if (best < 0) {
				return;
			}
			int next = i + steps[best];
			boolean joined = rivers[next] != 0;
			rivers[i] |= dirs[best];
			rivers[next] |= dirs[best ^ 1];
			if (joined) {
				return;
			}
			i = next;
		}
	}

	private static Biome biome(Noise noise, int x, int y, int elevation, boolean lake) {
		double heat = y / (double) SIZE + 0.12 * noise.at(x / 8.0, y / 8.0);
		double wet = noise.fbm(x / 11.0 + 80, y / 11.0, 3);
		boolean cold = heat < 0.25;
		boolean hot = heat > 0.66;
		if (elevation < 100) {
			return cold ? Biome.OCEAN_ARCTIC : hot ? Biome.OCEAN_TROPICAL : Biome.OCEAN_TEMPERATE;
		}
		if (lake) {
			return hot ? Biome.LAKE_TROPICAL_FRESHWATER : Biome.LAKE_TEMPERATE_FRESHWATER;
		}
		if (elevation >= 150) {
			return Biome.MOUNTAIN;
		}
		if (cold) {
			return heat < 0.12 ? Biome.GLACIER : wet > 0 ? Biome.FOREST_TAIGA : Biome.TUNDRA;
		}
		if (hot) {
			return wet > 0.25 ? Biome.FOREST_TROPICAL_MOIST_BROADLEAF : wet > 0.05 ? Biome.SAVANNA_TROPICAL
				: wet > -0.15 ? Biome.GRASSLAND_TROPICAL : wet > -0.3 ? Biome.DESERT_BADLAND : Biome.DESERT_SAND;
		}
		return wet > 0.35 ? Biome.SWAMP_TEMPERATE_FRESHWATER : wet > 0.12 ? Biome.FOREST_TEMPERATE_BROADLEAF
			: wet > -0.02 ? Biome.FOREST_TEMPERATE_CONIFER : wet > -0.25 ? Biome.GRASSLAND_TEMPERATE : Biome.SHRUBLAND_TEMPERATE;
	}
}
