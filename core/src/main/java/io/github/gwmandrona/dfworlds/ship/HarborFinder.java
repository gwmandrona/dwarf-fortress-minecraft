package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.terrain.Column;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** Looks for the best place for a harbor near a town: level ground at the shore, with deep water before it. */
public final class HarborFinder {
	/** What the land is like. */
	@FunctionalInterface
	public interface Land { Column at(int x, int z); }

	/** Where nothing may be built, because something else is there. */
	@FunctionalInterface
	public interface Taken { boolean at(int x, int z); }

	private static final int REACH = 230, STEP = 8, LOW = 60, HIGH = 71;
	/** The longest channel. */
	private static final int CHANNEL = 130;
	private static final double WAY = 0.09, MISS = 9;

	private final Land land;
	private final Map<Long, Column> known = new HashMap<>();

	public HarborFinder(Land land) { this.land = land; }

	private Column at(int x, int z) { return known.computeIfAbsent((long) x << 32 | z & 0xFFFFFFFFL, k -> land.at(x, z)); }

	private boolean isSea(int x, int z) { return at(x, z).feature() == Column.Feature.OCEAN; }

	/**
	 * The same place each time for the same land.
	 *
	 * @param radius of the town, where houses stand
	 */
	public Optional<Harbor> find(int site, int townX, int townZ, int radius, boolean large, Taken taken) {
		Harbor best = null;
		double least = Double.MAX_VALUE;
		int near = radius + (large ? 34 : 26);
		for (int dx = -near - REACH; dx <= near + REACH; dx += STEP) {
			for (int dz = -near - REACH; dz <= near + REACH; dz += STEP) {
				if (Math.max(Math.abs(dx), Math.abs(dz)) < near) continue;
				for (int quarter = 0; quarter < 4; quarter++) {
					Harbor harbor = new Harbor(site, large, townX + dx, townZ + dz, quarter, 0);
					double cost = Math.hypot(dx, dz) * WAY;
					if (cost >= least) continue;
					cost += rate(harbor, taken, least - cost);
					if (cost < least) {
						least = cost;
						best = harbor;
					}
				}
			}
		}
		return Optional.ofNullable(best).map(harbor -> new Harbor(site, large, harbor.x(), harbor.z(), harbor.quarter(), fairway(harbor)));
	}

	/** How much is wrong with a place, or more than {@code most} if it will not do. */
	private double rate(Harbor harbor, Taken taken, double most) {
		if (!sea(harbor, 0, 16) || sea(harbor, 0, -8) || !sea(harbor, 0, harbor.basinEnd())) return Double.MAX_VALUE;
		// The way out has to be deep all along.
		for (int dz = harbor.basinEnd() + 2; dz <= harbor.basinEnd() + 50; dz += 12) if (!sea(harbor, 0, dz)) return Double.MAX_VALUE;
		double cost = 0;
		int width = harbor.basinHalf() - 1, misses = 0;
		for (int dx = -width; dx <= width; dx += width / 2) {
			for (int dz = 10; dz <= harbor.basinEnd(); dz += 8) {
				if (!sea(harbor, dx, dz) && ++misses > (harbor.large() ? 4 : 3)) return Double.MAX_VALUE;
			}
		}
		cost += misses * MISS;
		misses = 0;
		int half = harbor.half();
		for (int dx = -half; dx <= half; dx += half / 3) {
			for (int dz = -harbor.back(); dz <= 0; dz += 4) {
				int x = harbor.worldX(dx, dz), z = harbor.worldZ(dx, dz);
				if (taken.at(x, z)) return Double.MAX_VALUE;
				Column column = at(x, z);
				if (column.isWater() || column.groundY() < LOW) {
					if (dz < -4 && ++misses > 6) return Double.MAX_VALUE;
				} else if (column.groundY() > HIGH) return Double.MAX_VALUE;
				else cost += Math.abs(column.groundY() - Harbor.LEVEL) * 0.6;
				if (cost + misses * MISS / 2 > most) return Double.MAX_VALUE;
			}
		}
		return cost + misses * MISS / 2;
	}

	private boolean sea(Harbor harbor, int dx, int dz) { return isSea(harbor.worldX(dx, dz), harbor.worldZ(dx, dz)); }

	private int fairway(Harbor harbor) {
		int end = harbor.basinEnd();
		for (int out = end; out < end + CHANNEL; out += 6) {
			boolean deep = true;
			for (int dx = -Harbor.CHANNEL; dx <= Harbor.CHANNEL && deep; dx += Harbor.CHANNEL) for (int more = 0; more <= 24 && deep; more += 8) deep = deep(harbor, dx, out + more);
			if (deep) return out;
		}
		return end + CHANNEL;
	}

	private boolean deep(Harbor harbor, int dx, int dz) {
		int x = harbor.worldX(dx, dz), z = harbor.worldZ(dx, dz);
		return isSea(x, z) && at(x, z).groundY() <= Harbor.DEEP;
	}
}
