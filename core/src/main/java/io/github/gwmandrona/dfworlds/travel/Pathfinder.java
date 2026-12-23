package io.github.gwmandrona.dfworlds.travel;

import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;

/** Finds the easiest way across the world map, one world tile at a time. It follows roads and goes around mountains and seas. */
public final class Pathfinder {
	private static final double ROAD = 0.8;
	private static final double SAILING = 0.6;

	private record Reached(int tile, double effort) {
	}

	private final DfWorld world;
	private final WorldScale scale;

	public Pathfinder(DfWorld world) {
		this.world = world;
		scale = WorldScale.of(world);
	}

	/**
	 * Takes block positions. Empty if only water leads there and the traveler has no boat.
	 */
	public Optional<Route> find(int fromX, int fromZ, int toX, int toZ, boolean hasBoat) {
		int from = tileAt(fromX, fromZ), to = tileAt(toX, toZ);
		int[] before = search(from, to, hasBoat);
		if (from != to && before[to] < 0) return Optional.empty();
		List<Integer> tiles = new ArrayList<>();
		for (int tile = to; tile != from; tile = before[tile]) tiles.addFirst(tile);
		List<Route.Stop> stops = new ArrayList<>();
		stops.add(new Route.Stop(fromX, fromZ, 0, 0, false));
		int half = scale.blocksPerTile() / 2;
		for (int tile : tiles) {
			// The last stretch goes straight to the destination, wherever in its tile that is.
			if (tile != to) add(stops, scale.blockX(tile % world.width()) + half, scale.blockZ(tile / world.width()) + half, tile);
		}
		add(stops, toX, toZ, to);
		return Optional.of(new Route(stops));
	}

	private void add(List<Route.Stop> stops, int x, int z, int tile) {
		Route.Stop last = stops.getLast();
		double length = Math.hypot(x - last.x(), z - last.z());
		stops.add(new Route.Stop(x, z, length, length * effort(world.tiles().get(tile)), isWater(world.tiles().get(tile))));
	}

	/** For each tile, the one before it on the best way there, or -1. */
	private int[] search(int from, int to, boolean hasBoat) {
		int width = world.width(), height = world.height();
		int[] before = new int[width * height];
		Arrays.fill(before, -1);
		double[] best = new double[before.length];
		Arrays.fill(best, Double.MAX_VALUE);
		best[from] = 0;
		PriorityQueue<Reached> open = new PriorityQueue<>((a, b) -> Double.compare(a.effort(), b.effort()));
		open.add(new Reached(from, 0));
		while (!open.isEmpty()) {
			Reached here = open.poll();
			if (here.tile() == to) break;
			if (here.effort() > best[here.tile()]) continue;
			int x = here.tile() % width, y = here.tile() / width;
			for (int dy = -1; dy <= 1; dy++) {
				for (int dx = -1; dx <= 1; dx++) {
					int nx = x + dx, ny = y + dy;
					if (dx == 0 && dy == 0 || nx < 0 || ny < 0 || nx >= width || ny >= height) continue;
					int next = ny * width + nx;
					// A place on the shore can be in a tile that is mostly water.
					if (!hasBoat && next != to && isWater(world.tiles().get(next))) continue;
					// Two waters that meet at a corner leave no way between them.
					if (!hasBoat && dx != 0 && dy != 0 && isWater(world.tile(nx, y)) && isWater(world.tile(x, ny))) continue;
					double effort = here.effort() + Math.hypot(dx, dy) * effort(world.tiles().get(next));
					if (effort >= best[next]) continue;
					best[next] = effort;
					before[next] = here.tile();
					open.add(new Reached(next, effort));
				}
			}
		}
		return before;
	}

	static boolean isWater(WorldTile tile) {
		return tile.biome().isOcean() || tile.biome().isLake() || tile.lake();
	}

	/** How many blocks of open grassland one block of this land is worth. */
	private static double effort(WorldTile tile) {
		if (isWater(tile)) return SAILING;
		if (tile.road()) return ROAD;
		if (tile.biome() == Biome.MOUNTAIN) return 2;
		String biome = tile.biome().name();
		double ground = biome.startsWith("SWAMP") || biome.startsWith("MARSH") ? 1.5
			: biome.startsWith("FOREST_TROPICAL") ? 1.4 : biome.startsWith("FOREST") || biome.equals("GLACIER") ? 1.2 : 1;
		// There is no bridge without a road, so look for a ford.
		return tile.river() ? ground + 0.2 : ground;
	}

	private int tileAt(int x, int z) {
		Coord tile = scale.tileAt(x, z);
		return Math.clamp(tile.y(), 0, world.height() - 1) * world.width() + Math.clamp(tile.x(), 0, world.width() - 1);
	}
}
