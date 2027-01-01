package io.github.gwmandrona.dfworlds.terrain;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Tarns, bog pools, water holes and the like: water that stands by itself. Each lies in a square of its own. */
final class Ponds {
	/** The shore is this wide. It stands above the water all around, so nothing runs out. */
	private static final double SHORE = 5;
	private static final int CELL = 56;
	private static final int TRIES = 8;

	/** The land as it would be without ponds. */
	interface Dry {
		/** Height of dry land that a pond may change, or NaN. */
		double at(int x, int z);
	}

	/** How likely a pond is around here, from 0 to 1, how far its ground may slope, and how large it gets. */
	interface Chance {
		double[] at(int x, int z);
	}

	record Pond(int x, int z, double radius, int level, double depth) {
	}

	private final Noise places;
	private final Dry dry;
	private final Chance chance;
	private final ConcurrentHashMap<Long, Optional<Pond>> found = new ConcurrentHashMap<>();

	Ponds(long seed, Dry dry, Chance chance) {
		places = new Noise(seed);
		this.dry = dry;
		this.chance = chance;
	}

	/** The pond whose water or shore covers a column, or null. */
	Pond at(int x, int z) {
		int cellX = Math.floorDiv(x, CELL);
		int cellZ = Math.floorDiv(z, CELL);
		long key = (long) cellX << 32 ^ cellZ & 0xffffffffL;
		Optional<Pond> pond = found.get(key);
		if (pond == null) {
			// Not computeIfAbsent: this asks for other places, and the answer is the same whoever finds it.
			pond = Optional.ofNullable(dig(cellX, cellZ));
			found.put(key, pond);
		}
		return pond.isPresent() && Math.hypot(x - pond.get().x, z - pond.get().z) < pond.get().radius * 1.5 + SHORE + 1 ? pond.get() : null;
	}

	/** Below 0 in the water, 0 to 1 on the shore. */
	double shore(Pond pond, int x, int z) {
		double away = Math.hypot(x - pond.x, z - pond.z) + pond.radius * (0.42 * places.at(x / 15.0, z / 15.0) + 0.12 * places.at(x / 6.0, z / 6.0));
		return away < pond.radius ? away / pond.radius - 1 : (away - pond.radius) / SHORE;
	}

	private Pond dig(int cellX, int cellZ) {
		for (int k = 0; k < TRIES; k++) {
			double size = places.random(cellX, cellZ, 10 * k + 1);
			int margin = 21;
			int x = cellX * CELL + margin + (int) (places.random(cellX, cellZ, 10 * k + 2) * (CELL - 2 * margin));
			int z = cellZ * CELL + margin + (int) (places.random(cellX, cellZ, 10 * k + 3) * (CELL - 2 * margin));
			double[] here = chance.at(x, z);
			// The dice are the same for every try, so a likely place is not certain to get one.
			if (places.random(cellX, cellZ, 0) >= here[0]) return null;
			double radius = Noise.lerp(size, 5, here[2]);
			double low = dry.at(x, z);
			double high = low;
			for (int turn = 0; turn < 12 && !Double.isNaN(low); turn++) {
				double angle = turn * Math.PI / 6;
				double edge = dry.at(x + (int) ((1.25 * radius + SHORE) * Math.cos(angle)), z + (int) ((1.25 * radius + SHORE) * Math.sin(angle)));
				low = Double.isNaN(edge) ? edge : Math.min(low, edge);
				high = Math.max(high, edge);
			}
			if (Double.isNaN(low) || high - low > here[1]) continue;
			return new Pond(x, z, radius, (int) Math.floor(low) - 1, 1.6 + 0.24 * radius);
		}
		return null;
	}
}
