package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.terrain.Column;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;

/** Finds ways for ships over deep water, around land and shoals. */
public final class SeaChart {
	/** Blocks to a square of the chart. */
	public static final int SQUARE = 32;
	private static final int MOST = 400_000;
	private static final double SHORE = 1.6, ICE = 4;

	private record Reached(long square, double cost, double guess) {}

	private final HarborFinder.Land land;
	/** Bounds of the world, in blocks. */
	private final int minX, minZ, maxX, maxZ;
	private final Map<Long, Boolean> deep = new HashMap<>();

	public SeaChart(HarborFinder.Land land, int minX, int minZ, int maxX, int maxZ) {
		this.land = land;
		this.minX = minX;
		this.minZ = minZ;
		this.maxX = maxX;
		this.maxZ = maxZ;
	}

	private static long key(int x, int z) { return (long) x << 32 | z & 0xFFFFFFFFL; }

	private static int x(long key) { return (int) (key >> 32); }

	private static int z(long key) { return (int) key; }

	private boolean isDeepAt(int x, int z) {
		Column column = land.at(x, z);
		return column.feature() == Column.Feature.OCEAN && column.groundY() <= Harbor.DEEP;
	}

	/** Whether ships can cross this square. */
	public synchronized boolean isDeep(int squareX, int squareZ) {
		return deep.computeIfAbsent(key(squareX, squareZ), k -> {
			int x = squareX * SQUARE + SQUARE / 2, z = squareZ * SQUARE + SQUARE / 2, off = SQUARE / 2;
			if (x < minX + SQUARE || z < minZ + SQUARE || x > maxX - SQUARE || z > maxZ - SQUARE) return false;
			return isDeepAt(x, z) && isDeepAt(x - off, z) && isDeepAt(x + off, z) && isDeepAt(x, z - off) && isDeepAt(x, z + off);
		});
	}

	private boolean isIcy(int squareX, int squareZ) {
		return land.at(squareX * SQUARE + SQUARE / 2, squareZ * SQUARE + SQUARE / 2).biome().contains("frozen");
	}

	/** The way from one place at sea to another, with its first and last points as given. Empty if land lies between them. */
	public Optional<Road> find(int fromX, int fromZ, int toX, int toZ) {
		long start = nearest(fromX, fromZ), goal = nearest(toX, toZ);
		if (start == Long.MIN_VALUE || goal == Long.MIN_VALUE) return Optional.empty();
		Map<Long, Long> before = new HashMap<>();
		Map<Long, Double> costs = new HashMap<>();
		PriorityQueue<Reached> next = new PriorityQueue<>((a, b) -> Double.compare(a.guess, b.guess));
		next.add(new Reached(start, 0, 0));
		costs.put(start, 0.0);
		for (int steps = 0; !next.isEmpty() && steps < MOST; steps++) {
			Reached here = next.poll();
			if (here.cost > costs.get(here.square)) continue;
			if (here.square == goal) return Optional.of(road(before, start, goal, fromX, fromZ, toX, toZ));
			int x = x(here.square), z = z(here.square);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (dx == 0 && dz == 0 || !isDeep(x + dx, z + dz) || !isDeep(x + dx, z) || !isDeep(x, z + dz)) continue;
					long there = key(x + dx, z + dz);
					// Captains keep away from the shore where they can, and from icebergs all the more.
					double cost = here.cost + Math.hypot(dx, dz) * (isIcy(x + dx, z + dz) ? ICE : isByShore(x + dx, z + dz) ? SHORE : 1);
					if (cost >= costs.getOrDefault(there, Double.MAX_VALUE)) continue;
					costs.put(there, cost);
					before.put(there, here.square);
					next.add(new Reached(there, cost, cost + Math.hypot(x(goal) - x - dx, z(goal) - z - dz)));
				}
			}
		}
		return Optional.empty();
	}

	private boolean isByShore(int x, int z) { return !isDeep(x + 1, z) || !isDeep(x - 1, z) || !isDeep(x, z + 1) || !isDeep(x, z - 1); }

	private long nearest(int blockX, int blockZ) {
		int x = Math.floorDiv(blockX, SQUARE), z = Math.floorDiv(blockZ, SQUARE);
		for (int away = 0; away <= 4; away++) {
			for (int dx = -away; dx <= away; dx++) {
				for (int dz = -away; dz <= away; dz++) if (Math.max(Math.abs(dx), Math.abs(dz)) == away && isDeep(x + dx, z + dz)) return key(x + dx, z + dz);
			}
		}
		return Long.MIN_VALUE;
	}

	private Road road(Map<Long, Long> before, long start, long goal, int fromX, int fromZ, int toX, int toZ) {
		List<Long> squares = new ArrayList<>();
		for (long at = goal; at != start; at = before.get(at)) squares.addFirst(at);
		squares.addFirst(start);
		List<Road.Point> points = new ArrayList<>();
		points.add(new Road.Point(fromX, fromZ));
		// Straight on for as long as the water is deep.
		int from = 0;
		points.add(middle(squares.getFirst()));
		while (from < squares.size() - 1) {
			int to = from + 1;
			for (int far = Math.min(squares.size() - 1, from + 60); far > to; far--) {
				if (isClear(squares.get(from), squares.get(far))) {
					to = far;
					break;
				}
			}
			points.add(middle(squares.get(to)));
			from = to;
		}
		points.add(new Road.Point(toX, toZ));
		return new Road(points);
	}

	private static Road.Point middle(long square) { return new Road.Point(x(square) * SQUARE + SQUARE / 2, z(square) * SQUARE + SQUARE / 2); }

	private boolean isClear(long from, long to) {
		// Whoever went around the ice does not cut through it after all.
		boolean icy = isIcy(x(from), z(from)) && isIcy(x(to), z(to));
		int steps = Math.max(Math.abs(x(to) - x(from)), Math.abs(z(to) - z(from))) * 3;
		for (int i = 1; i < steps; i++) {
			double part = i / (double) steps, x = x(from) + part * (x(to) - x(from)), z = z(from) + part * (z(to) - z(from));
			for (double dx = -0.3; dx <= 0.3; dx += 0.6) for (double dz = -0.3; dz <= 0.3; dz += 0.6) {
				int atX = (int) Math.round(x + dx), atZ = (int) Math.round(z + dz);
				if (!isDeep(atX, atZ) || !icy && isIcy(atX, atZ)) return false;
			}
		}
		return true;
	}
}
