package io.github.gwmandrona.dfworlds.terrain;

import java.util.Arrays;

/**
 * The common caves of new land, besides the three great caverns: winding tunnels, halls and mouths in the hillsides. It
 * also decides for every other hollow, such as the ones Minecraft's own carvers dig, whether it may be there and what
 * fills it: air, water or lava.
 */
final class Caves {
	/** Rock between these heights keeps the lakes of the three caverns in, from the lowest pair up. */
	private static final int[][] SHUT = {{-166, -148}, {-92, -74}, {-18, 0}};
	private static final int LOWEST = -188;
	/** Noise is known for every fourth block sideways and every fourth upwards, and blended in between. */
	private static final int STEP = 4;
	private static final int LEVELS = (DfTerrain.MAX_Y - LOWEST) / STEP + 2;
	private static final int MEMORY = 64;
	/** Waters under ground reach about this far. */
	private static final int WATERS = 56;
	private static final int WET_DEPTH = 18;
	/** How near to 0 both noises are in a tunnel, and how high the third one is in a hall. */
	private static final double TUNNEL = 0.116, HALL = 0.62;

	private final Noise first;
	private final Noise second;
	private final Noise halls;
	private final Noise places;
	private final Corner[] memory = new Corner[MEMORY * MEMORY];

	/** Whether a way down to the first cavern passes near, which must stay dry. */
	interface Ways {
		boolean near(int x, int z);
	}

	private final Ways ways;

	/** What lies at one corner of the grid, for all heights. */
	private record Corner(int x, int z, float[] first, float[] second, float[] hall) {
	}

	/** Water or lava that fills hollows from {@code bottom} to {@code level}. The rock around it is whole. */
	private record Water(int bottom, int level, Block block) {
	}

	Caves(long seed, Ways ways) {
		first = new Noise(seed);
		second = new Noise(seed + 1);
		halls = new Noise(seed + 2);
		places = new Noise(seed + 3);
		this.ways = ways;
	}

	/** Which hollows there may be in one column. */
	final class Place {
		private final DfTerrain.Spot spot;
		private final int top;
		private final Water[][] near;

		private Place(DfTerrain.Spot spot) {
			this.spot = spot;
			int ground = spot.column().groundY();
			top = Math.min(spot.roof(), ground);
			near = waters(spot.x(), spot.z());
		}

		/** What a hollow here holds, or null if the rock must stay whole. */
		Block at(int y) {
			if (y > top || y < LOWEST) return null;
			for (int[] shut : SHUT) {
				if (y >= shut[0] && y <= shut[1]) return null;
			}
			if (spot.sea()) {
				return y >= 40 ? Block.WATER : y >= 36 ? null : inner(y);
			}
			return inner(y);
		}

		private Block inner(int y) {
			if (y <= -178) return Block.LAVA;
			Block block = Block.AIR;
			for (int kind = 0; kind < near[0].length; kind++) {
				Water here = near[0][kind];
				if (here != null && y >= here.bottom - 3 && y <= here.level) {
					if (y < here.bottom) return null;
					block = here.block;
				}
				// Walls keep the water in where another kind of country begins.
				for (int side = 1; side < near.length; side++) {
					Water there = near[side][kind];
					boolean inHere = here != null && y >= here.bottom - 3 && y <= here.level;
					boolean inThere = there != null && y >= there.bottom - 3 && y <= there.level;
					if (inHere != inThere) return null;
				}
			}
			return block;
		}
	}

	Place place(DfTerrain.Spot spot) {
		return new Place(spot);
	}

	/** Hollows out one column. Only rock and soil give way. */
	void carve(DfTerrain.Spot spot, Underground.Cavern[] caverns, Block[] out) {
		Place place = place(spot);
		int x = spot.x(), z = spot.z();
		int gx = Math.floorDiv(x, STEP), gz = Math.floorDiv(z, STEP);
		double fx = Math.floorMod(x, STEP) / (double) STEP, fz = Math.floorMod(z, STEP) / (double) STEP;
		Corner a = corner(gx, gz), b = corner(gx + 1, gz), c = corner(gx, gz + 1), d = corner(gx + 1, gz + 1);
		int ground = spot.column().groundY();
		// Most hillsides are whole. Mouths open only here and there.
		double mouth = Noise.smooth(places.at(x / 95.0, z / 95.0), 0.12, 0.3);
		float[] one = new float[2], two = new float[2], hall = new float[2];
		int levels = Math.min(LEVELS - 1, (place.top - LOWEST) / STEP + 1);
		for (int level = 0; level < levels; level++) {
			if (level == 0) {
				one[1] = blend(a.first, b.first, c.first, d.first, 0, fx, fz);
				two[1] = blend(a.second, b.second, c.second, d.second, 0, fx, fz);
				hall[1] = blend(a.hall, b.hall, c.hall, d.hall, 0, fx, fz);
			}
			one[0] = one[1];
			two[0] = two[1];
			hall[0] = hall[1];
			one[1] = blend(a.first, b.first, c.first, d.first, level + 1, fx, fz);
			two[1] = blend(a.second, b.second, c.second, d.second, level + 1, fx, fz);
			hall[1] = blend(a.hall, b.hall, c.hall, d.hall, level + 1, fx, fz);
			// Nothing can be open between two heights that are both far from it on the same side.
			if (hall[0] < HALL && hall[1] < HALL && (isFar(one) || isFar(two))) continue;
			for (int part = 0; part < STEP; part++) {
				int y = LOWEST + level * STEP + part;
				if (y > place.top) break;
				double up = part / (double) STEP;
				double cover = Noise.smooth(ground - y, 5, 16);
				double open = Math.max(cover, mouth);
				if (open <= 0) continue;
				double n1 = Noise.lerp(up, one[0], one[1]), n2 = Noise.lerp(up, two[0], two[1]), n3 = Noise.lerp(up, hall[0], hall[1]);
				boolean tunnel = n1 * n1 + n2 * n2 < TUNNEL * TUNNEL * open;
				if (!tunnel && n3 < HALL + 0.5 * (1 - Noise.smooth(ground - y, 14, 34))) continue;
				hollow(place, caverns, y, out);
			}
		}
	}

	private static boolean isFar(float[] values) {
		return values[0] > TUNNEL && values[1] > TUNNEL || values[0] < -TUNNEL && values[1] < -TUNNEL;
	}

	/** Opens one block if it may be open. Returns false if it stays as it is. */
	static boolean hollow(Place place, Underground.Cavern[] caverns, int y, Block[] out) {
		Block now = out[y - DfTerrain.MIN_Y];
		if (now == Block.AIR || now == Block.WATER || now == Block.LAVA || now == Block.OBSIDIAN || now == Block.ADAMANTINE || now == Block.BEDROCK) return false;
		for (Underground.Cavern cavern : caverns) {
			// What grows in a cavern keeps its ground.
			if (cavern.open() && y >= cavern.floor() - 3 && y <= cavern.ceiling() - 1) return false;
		}
		Block block = place.at(y);
		if (block == null) return false;
		out[y - DfTerrain.MIN_Y] = block;
		return true;
	}

	private static float blend(float[] a, float[] b, float[] c, float[] d, int level, double fx, double fz) {
		return (float) Noise.lerp(fz, Noise.lerp(fx, a[level], b[level]), Noise.lerp(fx, c[level], d[level]));
	}

	private Corner corner(int gx, int gz) {
		int place = (gz & MEMORY - 1) * MEMORY + (gx & MEMORY - 1);
		Corner known = memory[place];
		if (known == null || known.x != gx || known.z != gz) {
			double x = gx * STEP, z = gz * STEP;
			known = new Corner(gx, gz, new float[LEVELS], new float[LEVELS], new float[LEVELS]);
			double bendX = 14 * places.at(x / 70, z / 70 + 30), bendZ = 14 * places.at(x / 70 + 30, z / 70);
			for (int level = 0; level < LEVELS; level++) {
				double y = LOWEST + level * STEP;
				known.first[level] = (float) first.at3((x + bendX) / 44, y / 27, z / 44);
				known.second[level] = (float) second.at3(x / 44, y / 27, (z + bendZ) / 44);
				known.hall[level] = (float) (halls.at3(x / 58, y / 25, z / 58) + 0.25 * halls.at3(x / 17, y / 13, z / 17 + 90));
			}
			memory[place] = known;
		}
		return known;
	}

	/** The waters of the country that a column is in, and then those of its neighbours if it is right at the border. */
	private Water[][] waters(int x, int z) {
		double u = (x + 7 * places.at(x / 23.0, z / 23.0 + 60)) / WATERS;
		double v = (z + 7 * places.at(x / 23.0 + 60, z / 23.0)) / WATERS;
		int cellX = (int) Math.floor(u), cellZ = (int) Math.floor(v);
		double[] away = new double[9];
		int best = 0;
		for (int k = 0; k < 9; k++) {
			int cx = cellX + k % 3 - 1, cz = cellZ + k / 3 - 1;
			away[k] = Math.hypot(cx + places.random(cx, cz, 1) - u, cz + places.random(cx, cz, 2) - v);
			if (away[k] < away[best]) best = k;
		}
		Water[][] found = new Water[9][];
		int count = 0;
		found[count++] = waterOf(cellX + best % 3 - 1, cellZ + best / 3 - 1);
		for (int k = 0; k < 9; k++) {
			if (k != best && away[k] - away[best] < 4.5 / WATERS) found[count++] = waterOf(cellX + k % 3 - 1, cellZ + k / 3 - 1);
		}
		return Arrays.copyOf(found, count);
	}

	private final java.util.concurrent.ConcurrentHashMap<Long, Water[]> known = new java.util.concurrent.ConcurrentHashMap<>();

	private Water[] waterOf(int cx, int cz) {
		return known.computeIfAbsent((long) cx << 32 ^ cz & 0xffffffffL, key -> {
			Water[] waters = new Water[4];
			boolean dry = ways.near(cx * WATERS + WATERS / 2, cz * WATERS + WATERS / 2);
			// Only between the caverns, whose own openings must not fill up.
			if (places.random(cx, cz, 3) < 0.4 && !dry) {
				int level = 46 + (int) (18 * places.random(cx, cz, 4));
				waters[0] = new Water(Math.max(41, level - WET_DEPTH), level, Block.WATER);
			}
			if (places.random(cx, cz, 5) < 0.35 && !dry) {
				int level = 90 + (int) (70 * places.random(cx, cz, 6));
				waters[1] = new Water(level - WET_DEPTH, level, Block.WATER);
			}
			if (places.random(cx, cz, 7) < 0.3) waters[2] = new Water(-34, -27, places.random(cx, cz, 8) < 0.35 ? Block.LAVA : Block.WATER);
			if (places.random(cx, cz, 9) < 0.5) waters[3] = new Water(-107, -100, Block.LAVA);
			return waters;
		});
	}

	/** Which kind of cave this is, outside of the great caverns, or null for plain rock. */
	String biomeAt(int x, int y, int z, DfTerrain.Spot spot) {
		double[] mix = spot.mix();
		if (y > spot.column().groundY() - 14 || spot.sea()) return null;
		double kind = 1.5 * places.fbm(x / 130.0, z / 130.0 + 200 + (y > 0 ? 0 : 50), 2);
		if (y >= -60 && y <= -19 && mix[Relief.MOUNT] > 0.45 && kind > -0.25) return "minecraft:deep_dark";
		if (mix[Relief.FIRE] > 0.45 && kind > -0.35 || spot.fire() < 400 && kind > -0.3) return "minecraft:sulfur_caves";
		if (y > 40 && (mix[Relief.HEAT] < 0.2 || spot.column().groundY() > spot.snowLine() + 6) && kind > -0.2) return "minecraft:ice_caves";
		if (kind > 0.38 && mix[Relief.WET] > 0.45) return "minecraft:lush_caves";
		return kind < -0.38 ? "minecraft:dripstone_caves" : null;
	}
}
