package io.github.gwmandrona.dfworlds.genesis;

import io.github.gwmandrona.dfworlds.model.*;
import java.util.*;

/**
 * The land of a new world, one value for each tile: height first, then warmth and rain, then the way the water takes, and
 * from all of that the biomes. What it looks like from close by is up to {@code terrain}, as it is for an exported world.
 */
final class Lands {
	/** What the exported heights mean: the sea lies below the first, and mountains begin at the second. */
	static final int SHORE = 100, MOUNTAIN = 150;
	private static final int[] DX = {0, 0, -1, 1}, DY = {-1, 1, 0, 0};
	private static final int[] BITS = {WorldTile.RIVER_NORTH, WorldTile.RIVER_SOUTH, WorldTile.RIVER_WEST, WorldTile.RIVER_EAST};
	private static final int[] BACK = {WorldTile.RIVER_SOUTH, WorldTile.RIVER_NORTH, WorldTile.RIVER_EAST, WorldTile.RIVER_WEST};
	/** Water that comes from one tile of average rain, as the game counts it. The greatest rivers it knows carry 40000. */
	private static final double RAIN = 120;
	private static final int GREATEST = 36_000;
	private static final int SMALLEST_REGION = 3;

	final int size;
	final int[] elevation, evilness, savagery, volcanism;
	final double[] warmth, rain;
	final Biome[] biome;
	final WorldTile.Peak[] peak;
	final boolean[] lake;
	final int[] riverDirs;
	/** The tile that the water of each tile runs to, or -1. */
	private final int[] down;
	private final double[] flow;
	/** The number of the landmass each tile belongs to, or -1 at sea. The largest is number 0. */
	final int[] landmass;
	final List<List<Integer>> landmasses = new ArrayList<>();
	private final Random dice;

	Lands(int size, long seed) {
		this.size = size;
		int n = size * size;
		dice = new Random(seed);
		elevation = new int[n];
		evilness = new int[n];
		savagery = new int[n];
		volcanism = new int[n];
		warmth = new double[n];
		rain = new double[n];
		biome = new Biome[n];
		peak = new WorldTile.Peak[n];
		lake = new boolean[n];
		riverDirs = new int[n];
		down = new int[n];
		flow = new double[n];
		landmass = new int[n];
		raise();
		climate();
		drain();
		peaks();
		grow();
		align();
		divide();
	}

	int x(int tile) { return tile % size; }
	int y(int tile) { return tile / size; }
	Coord coord(int tile) { return new Coord(x(tile), y(tile)); }
	int tile(Coord at) { return at.y() * size + at.x(); }
	boolean isSea(int tile) { return elevation[tile] < SHORE; }
	boolean isMountain(int tile) { return elevation[tile] >= MOUNTAIN; }

	/** How far apart two tiles are, in tiles. */
	double distance(int a, int b) { return Math.sqrt(square(x(a) - x(b)) + square(y(a) - y(b))); }

	private static double square(double value) { return value * value; }

	/** Next to it, not counting corners. */
	List<Integer> around(int tile) {
		List<Integer> near = new ArrayList<>(4);
		for (int d = 0; d < 4; d++) {
			int next = step(tile, d);
			if (next >= 0) near.add(next);
		}
		return near;
	}

	private int step(int tile, int direction) {
		int x = x(tile) + DX[direction], y = y(tile) + DY[direction];
		return x < 0 || y < 0 || x >= size || y >= size ? -1 : y * size + x;
	}

	/** A value that this share of them lies below. */
	private static double quantile(double[] values, double share) {
		double[] sorted = values.clone();
		Arrays.sort(sorted);
		return sorted[Math.clamp((int) (share * sorted.length), 0, sorted.length - 1)];
	}

	/**
	 * Continents, and ranges of mountains along ridges. How much is sea and how much is mountain is fixed by share and not by
	 * height, so that no seed gives a world without one of them.
	 */
	private void raise() {
		int n = size * size;
		Noise shape = new Noise(dice), detail = new Noise(dice), range = new Noise(dice), where = new Noise(dice);
		double continents = size / (2.2 + 1.6 * dice.nextDouble()), sea = 0.40 + 0.14 * dice.nextDouble(), high = 0.86 + 0.05 * dice.nextDouble();
		double[] land = new double[n], rough = new double[n];
		for (int i = 0; i < n; i++) {
			double x = x(i), y = y(i), u = Math.abs(2 * x / (size - 1) - 1), v = Math.abs(2 * y / (size - 1) - 1), edge = Math.max(u, v);
			double round = 0.5 * edge + 0.5 * Math.sqrt((u * u + v * v) / 1.6);
			land[i] = 0.7 * shape.at(x, y, continents, 3) + 0.3 * detail.at(x, y, 8, 3) - 0.5 * StrictMath.pow(round, 3.5);
			// The world ends in open sea, so nothing is cut off there.
			if (edge > 0.965) land[i] = -1;
		}
		double shore = quantile(land, sea);
		double[] above = new double[n];
		for (int i = 0; i < n; i++) {
			double x = x(i), y = y(i);
			double ranges = square(range.ridge(x, y, size / 3.4, 2)) * Math.clamp((where.at(x, y, size / 3.0, 2) - 0.32) * 3, 0, 1);
			double inland = Math.clamp((land[i] - shore) * 9, 0, 1);
			rough[i] = land[i] <= shore ? -1 : 0.45 * (land[i] - shore) + inland * (0.8 * ranges + 0.16 * detail.at(x + 90, y, 5, 2));
			above[i] = rough[i];
		}
		double[] dry = Arrays.stream(above).filter(h -> h >= 0).toArray();
		double foot = quantile(dry, high), top = quantile(dry, 1), deepest = Arrays.stream(land).filter(h -> h > -1).min().orElse(0);
		for (int i = 0; i < n; i++) {
			if (rough[i] < 0) {
				double depth = land[i] <= -1 ? 1 : (shore - land[i]) / Math.max(1e-6, shore - deepest);
				elevation[i] = Math.clamp((int) (SHORE - 4 - 90 * Math.sqrt(Math.clamp(depth, 0, 1))), 1, SHORE - 1);
			} else if (rough[i] < foot) {
				elevation[i] = SHORE + 1 + (int) (47 * StrictMath.pow(rough[i] / foot, 1.25));
			} else {
				elevation[i] = MOUNTAIN + (int) (185 * (rough[i] - foot) / Math.max(1e-6, top - foot));
			}
		}
	}

	/** One pole is cold and the other end is hot. Rain comes with the wind from the sea, and falls before the mountains. */
	private void climate() {
		Noise heat = new Noise(dice), wet = new Noise(dice);
		boolean north = dice.nextBoolean(), west = dice.nextBoolean();
		for (int i = 0; i < size * size; i++) {
			double far = y(i) / (size - 1.0);
			warmth[i] = 0.94 * (north ? far : 1 - far) + 0.03 + 0.2 * (heat.at(x(i), y(i), 14, 3) - 0.5) - 0.0016 * Math.max(0, elevation[i] - 125);
		}
		double[] blown = new double[size * size];
		for (int y = 0; y < size; y++) {
			double air = 0.8;
			for (int step = 0; step < size; step++) {
				int i = y * size + (west ? step : size - 1 - step);
				if (isSea(i)) {
					air = Math.min(1, air + 0.14);
					blown[i] = air;
				} else {
					double falls = isMountain(i) ? 0.24 : 0.045;
					blown[i] = air;
					air = Math.max(0.12, air * (1 - falls));
				}
			}
		}
		for (int i = 0; i < size * size; i++) {
			double sum = 0, all = 0;
			for (int dy = -2; dy <= 2; dy++) for (int dx = -1; dx <= 1; dx++) {
				int x = x(i) + dx, y = y(i) + dy;
				if (x < 0 || y < 0 || x >= size || y >= size) continue;
				sum += blown[y * size + x];
				all++;
			}
			rain[i] = 0.42 * sum / all + 0.58 * Math.clamp((wet.at(x(i), y(i), 13, 3) - 0.5) * 1.7 + 0.5, 0, 1);
		}
		// Which places are wetter than others follows from the wind. How much desert and forest there is should not.
		double[] dry = java.util.stream.IntStream.range(0, rain.length).filter(i -> !isSea(i)).mapToDouble(i -> rain[i]).sorted().toArray();
		for (int i = 0; i < rain.length; i++) {
			int rank = Arrays.binarySearch(dry, rain[i]);
			rain[i] = 0.35 * rain[i] + 0.65 * (0.16 + 0.68 * (rank < 0 ? -rank - 1 : rank) / dry.length);
		}
	}

	/**
	 * Lets the rain run to the sea. Water is followed up from the coast, always at the lowest place first, so every hollow has a
	 * way out. A hollow that has to fill up deep before it runs over becomes a lake.
	 */
	private void drain() {
		int n = size * size;
		double[] surface = new double[n];
		Noise bed = new Noise(dice);
		boolean[] seen = new boolean[n];
		PriorityQueue<Integer> open = new PriorityQueue<>((a, b) -> surface[a] != surface[b] ? Double.compare(surface[a], surface[b]) : Integer.compare(a, b));
		Arrays.fill(down, -1);
		for (int i = 0; i < n; i++) {
			// Flat land would drain in straight lines.
			surface[i] = elevation[i] + 5 * bed.at(x(i), y(i), 3, 2);
			if (isSea(i)) {
				seen[i] = true;
				open.add(i);
			}
		}
		List<Integer> order = new ArrayList<>();
		double[] ground = surface.clone();
		while (!open.isEmpty()) {
			int at = open.poll();
			if (!isSea(at)) order.add(at);
			for (int next : around(at)) {
				if (seen[next]) continue;
				seen[next] = true;
				down[next] = at;
				surface[next] = Math.max(ground[next], (isSea(at) ? 0 : surface[at]) + 0.001);
				open.add(next);
			}
		}
		for (int i : order) lake[i] = surface[i] - ground[i] > 2.4 && !isMountain(i) && around(i).stream().noneMatch(this::isSea);
		for (int k = order.size() - 1; k >= 0; k--) {
			int i = order.get(k);
			flow[i] += 0.25 + 1.5 * rain[i];
			flow[down[i]] += flow[i];
		}
		double[] all = order.stream().mapToDouble(i -> flow[i]).toArray();
		double least = Math.max(5, quantile(all, 0.88));
		// From the mouth up, so the land along a river never lies lower than further down.
		for (int i : order) {
			if (flow[i] < least) continue;
			for (int d = 0; d < 4; d++) {
				if (step(i, d) != down[i]) continue;
				riverDirs[i] |= BITS[d];
				riverDirs[down[i]] |= BACK[d];
			}
			if (!isSea(down[i])) elevation[i] = Math.max(elevation[i], elevation[down[i]]);
		}
	}

	private void peaks() {
		int n = size * size;
		Arrays.fill(peak, WorldTile.Peak.NONE);
		List<Integer> high = new ArrayList<>();
		for (int i = 0; i < n; i++) if (isMountain(i) && riverDirs[i] == 0) high.add(i);
		high.sort(Comparator.comparingInt((Integer i) -> -elevation[i]).thenComparingInt(i -> i));
		List<Integer> chosen = new ArrayList<>();
		int most = Math.max(3, size / 6);
		for (int i : high) {
			if (chosen.size() < most && chosen.stream().allMatch(p -> distance(p, i) > 3.5)) chosen.add(i);
		}
		Collections.shuffle(chosen, dice);
		int volcanoes = Math.min(chosen.size(), 1 + dice.nextInt(3));
		for (int k = 0; k < chosen.size(); k++) peak[chosen.get(k)] = k < volcanoes ? WorldTile.Peak.VOLCANO : WorldTile.Peak.MOUNTAIN;
		for (int i = 0; i < n; i++) for (int k = 0; k < volcanoes; k++) {
			int at = chosen.get(k);
			volcanism[i] = Math.max(volcanism[i], at == i ? 100 : (int) Math.max(0, 60 - 12 * distance(at, i)));
		}
	}

	private void grow() {
		Noise soak = new Noise(dice);
		for (int i = 0; i < size * size; i++) {
			double heat = warmth[i], wet = rain[i], swamp = soak.at(x(i), y(i), 6, 2);
			boolean low = elevation[i] < 118;
			if (isSea(i)) biome[i] = heat < 0.2 ? Biome.OCEAN_ARCTIC : heat > 0.68 ? Biome.OCEAN_TROPICAL : Biome.OCEAN_TEMPERATE;
			else if (isMountain(i)) biome[i] = Biome.MOUNTAIN;
			else if (lake[i]) biome[i] = heat > 0.68 ? Biome.LAKE_TROPICAL_FRESHWATER : Biome.LAKE_TEMPERATE_FRESHWATER;
			else if (heat < 0.09) biome[i] = Biome.GLACIER;
			else if (heat < 0.2) biome[i] = Biome.TUNDRA;
			else if (heat < 0.31) biome[i] = wet > 0.36 ? Biome.FOREST_TAIGA : Biome.TUNDRA;
			else if (heat < 0.68) biome[i] = low && wet > 0.6 && swamp > 0.62 ? (swamp > 0.72 ? Biome.SWAMP_TEMPERATE_FRESHWATER : Biome.MARSH_TEMPERATE_FRESHWATER)
				: wet < 0.3 ? Biome.DESERT_ROCK : wet < 0.36 ? Biome.DESERT_BADLAND : wet < 0.44 ? Biome.SAVANNA_TEMPERATE : wet < 0.55 ? Biome.GRASSLAND_TEMPERATE
				: wet < 0.6 ? Biome.SHRUBLAND_TEMPERATE : heat < 0.45 ? Biome.FOREST_TEMPERATE_CONIFER : Biome.FOREST_TEMPERATE_BROADLEAF;
			else biome[i] = low && wet > 0.6 && swamp > 0.62 ? (around(i).stream().anyMatch(this::isSea) ? Biome.SWAMP_MANGROVE : Biome.SWAMP_TROPICAL_FRESHWATER)
				: wet < 0.38 ? Biome.DESERT_SAND : wet < 0.43 ? Biome.DESERT_BADLAND : wet < 0.52 ? Biome.SAVANNA_TROPICAL : wet < 0.58 ? Biome.GRASSLAND_TROPICAL
				: wet < 0.62 ? Biome.SHRUBLAND_TROPICAL : wet < 0.7 ? Biome.FOREST_TROPICAL_DRY_BROADLEAF : Biome.FOREST_TROPICAL_MOIST_BROADLEAF;
		}
	}

	/** Good, evil and savage lands, again by share: about a tenth of the land is evil and a seventh is good. */
	private void align() {
		Noise side = new Noise(dice), wild = new Noise(dice);
		int n = size * size;
		double[] sides = new double[n], wilds = new double[n];
		for (int i = 0; i < n; i++) {
			sides[i] = side.at(x(i), y(i), 11, 2);
			wilds[i] = wild.at(x(i), y(i), 12, 2);
		}
		double[] dry = java.util.stream.IntStream.range(0, n).filter(i -> !isSea(i)).mapToDouble(i -> sides[i]).toArray();
		double good = quantile(dry, 0.14), evil = quantile(dry, 0.9), savage = quantile(wilds, 0.8);
		for (int i = 0; i < n; i++) {
			evilness[i] = sides[i] < good ? 10 : sides[i] >= evil ? 85 : Math.clamp((int) (34 + 31 * (sides[i] - good) / Math.max(1e-6, evil - good)), 34, 65);
			savagery[i] = wilds[i] >= savage ? 80 : Math.clamp((int) (65 * wilds[i] / Math.max(1e-6, savage)), 0, 65);
		}
	}

	private void divide() {
		Arrays.fill(landmass, -1);
		boolean[] seen = new boolean[size * size];
		for (int i = 0; i < seen.length; i++) if (!seen[i] && !isSea(i)) landmasses.add(flood(i, seen, (a, b) -> !isSea(b)));
		landmasses.sort(Comparator.comparingInt((List<Integer> l) -> -l.size()).thenComparingInt(List::getFirst));
		for (int k = 0; k < landmasses.size(); k++) for (int tile : landmasses.get(k)) landmass[tile] = k;
	}

	private interface Alike {
		boolean test(int from, int to);
	}

	private List<Integer> flood(int start, boolean[] seen, Alike alike) {
		List<Integer> found = new ArrayList<>(List.of(start));
		seen[start] = true;
		for (int k = 0; k < found.size(); k++) {
			int at = found.get(k);
			for (int next : around(at)) {
				if (seen[next] || !alike.test(at, next)) continue;
				seen[next] = true;
				found.add(next);
			}
		}
		Collections.sort(found);
		return found;
	}

	/** @param roads tiles that a road crosses */
	List<WorldTile> tiles(Set<Integer> roads) {
		List<WorldTile> tiles = new ArrayList<>();
		for (int i = 0; i < size * size; i++) {
			tiles.add(new WorldTile(x(i), y(i), biome[i], evilness[i], savagery[i], elevation[i], lake[i], riverDirs[i] != 0, roads.contains(i), volcanism[i], peak[i], riverDirs[i]));
		}
		return tiles;
	}

	private String kindOf(int tile) {
		String name = biome[tile].name();
		return switch (name.contains("_") ? name.substring(0, name.indexOf('_')) : name) {
			case "OCEAN" -> "Ocean";
			case "LAKE" -> "Lake";
			case "MOUNTAIN" -> "Mountains";
			case "GLACIER" -> "Glacier";
			case "TUNDRA" -> "Tundra";
			case "FOREST" -> "Forest";
			case "DESERT" -> "Desert";
			case "MARSH", "SWAMP" -> "Wetland";
			case "SHRUBLAND" -> "Hills";
			default -> "Grassland";
		};
	}

	private String sideOf(int tile) { return evilness[tile] >= 66 ? "evil" : evilness[tile] < 33 ? "good" : "neutral"; }

	/** Stretches of the same kind of land. Those of only a tile or two are part of a larger one next to them. */
	List<Region> regions(Tongue tongue) {
		int n = size * size;
		int[] part = new int[n];
		boolean[] seen = new boolean[n];
		List<List<Integer>> parts = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			if (seen[i]) continue;
			List<Integer> tiles = flood(i, seen, (a, b) -> kindOf(a).equals(kindOf(b)) && sideOf(a).equals(sideOf(b)));
			for (int tile : tiles) part[tile] = parts.size();
			parts.add(tiles);
		}
		for (int k = 0; k < parts.size(); k++) {
			List<Integer> tiles = parts.get(k);
			if (tiles.size() >= SMALLEST_REGION || kindOf(tiles.getFirst()).equals("Lake")) continue;
			int self = k;
			OptionalInt larger = tiles.stream().flatMap(t -> around(t).stream()).filter(t -> part[t] != self && isSea(t) == isSea(tiles.getFirst()))
				.mapToInt(t -> part[t]).filter(p -> parts.get(p).size() >= SMALLEST_REGION).min();
			if (larger.isEmpty()) continue;
			for (int tile : tiles) part[tile] = larger.getAsInt();
			parts.get(larger.getAsInt()).addAll(tiles);
			parts.set(k, List.of());
		}
		List<Region> regions = new ArrayList<>();
		for (List<Integer> tiles : parts) {
			if (tiles.isEmpty()) continue;
			String kind = kindOf(tiles.getFirst()), side = sideOf(tiles.getFirst());
			regions.add(new Region(regions.size(), tongue.region(kind, side), kind, side, tiles.stream().sorted().map(this::coord).toList()));
		}
		return regions;
	}

	List<Landmass> landmasses(Tongue tongue) {
		List<Landmass> all = new ArrayList<>();
		for (List<Integer> tiles : landmasses) {
			IntSummaryStatistics across = tiles.stream().mapToInt(this::x).summaryStatistics(), along = tiles.stream().mapToInt(this::y).summaryStatistics();
			all.add(new Landmass(all.size(), tongue.land(tiles.size() >= 60), new Coord(across.getMin(), along.getMin()), new Coord(across.getMax(), along.getMax())));
		}
		return all;
	}

	List<MountainPeak> peaks(Tongue tongue) {
		List<MountainPeak> all = new ArrayList<>();
		for (int i = 0; i < peak.length; i++) {
			if (peak[i] != WorldTile.Peak.NONE) all.add(new MountainPeak(all.size(), tongue.peak(), coord(i), elevation[i], peak[i] == WorldTile.Peak.VOLCANO));
		}
		return all;
	}

	/** The longest first. Each of the others ends where it meets one that is on the list already. */
	List<River> rivers(Tongue tongue) {
		List<Integer> springs = new ArrayList<>();
		for (int i = 0; i < riverDirs.length; i++) {
			int at = i;
			if (riverDirs[i] != 0 && !isSea(i) && around(i).stream().noneMatch(a -> riverDirs[a] != 0 && !isSea(a) && down[a] == at)) springs.add(i);
		}
		springs.sort(Comparator.comparingInt((Integer i) -> -lengthFrom(i)).thenComparingInt(i -> i));
		List<River> rivers = new ArrayList<>();
		Set<Integer> named = new HashSet<>();
		for (int spring : springs) {
			List<River.Point> path = new ArrayList<>();
			int at = spring;
			while (!isSea(at) && named.add(at)) {
				path.add(new River.Point(x(at), y(at), (int) Math.min(GREATEST, RAIN * flow[at]), 8, elevation[at]));
				at = down[at];
			}
			if (!path.isEmpty()) rivers.add(new River(tongue.river(), List.copyOf(path), coord(at)));
		}
		return rivers;
	}

	private int lengthFrom(int spring) {
		int length = 0;
		for (int at = spring; !isSea(at); at = down[at]) length++;
		return length;
	}

	/** Three caverns, the magma sea and what is below it, under each landmass. */
	List<UndergroundRegion> underground() {
		List<UndergroundRegion> all = new ArrayList<>();
		String[] kinds = {"cavern", "cavern", "cavern", "magma", "underworld"};
		for (List<Integer> land : landmasses) {
			List<Coord> tiles = land.stream().map(this::coord).toList();
			for (int depth = 1; depth <= kinds.length; depth++) all.add(new UndergroundRegion(all.size(), kinds[depth - 1], depth, tiles));
		}
		return all;
	}

	/** The easiest way over land between two tiles, both included. Empty if there is none, or none that anybody would build. */
	List<Integer> way(int from, int to, Set<Integer> roads) {
		double[] cost = new double[size * size];
		int[] came = new int[size * size];
		Arrays.fill(cost, Double.MAX_VALUE);
		Arrays.fill(came, -1);
		PriorityQueue<double[]> open = new PriorityQueue<>((a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]));
		cost[from] = 0;
		open.add(new double[] {0, from});
		while (!open.isEmpty()) {
			double[] entry = open.poll();
			int at = (int) entry[1];
			if (entry[0] > cost[at]) continue;
			if (at == to) break;
			for (int next : around(at)) {
				if (isSea(next) || lake[next] || isMountain(next) && next != to) continue;
				double step = (roads.contains(next) ? 0.35 : 1 + 0.08 * Math.abs(elevation[next] - elevation[at]) + (riverDirs[next] != 0 ? 0.8 : 0)) + cost[at];
				if (step >= cost[next]) continue;
				cost[next] = step;
				came[next] = at;
				open.add(new double[] {step, next});
			}
		}
		if (cost[to] == Double.MAX_VALUE) return List.of();
		LinkedList<Integer> way = new LinkedList<>();
		for (int at = to; at >= 0; at = came[at]) way.addFirst(at);
		return way;
	}
}
