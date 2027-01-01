package io.github.gwmandrona.dfworlds.terrain;

/** Small, allocation-free, seeded noise. Deterministic across platforms (pure arithmetic, no java.util.Random). */
final class Noise {
	private final long seed;

	Noise(long seed) {
		this.seed = seed;
	}

	static long mix(long h) {
		h ^= h >>> 33;
		h *= 0xff51afd7ed558ccdL;
		h ^= h >>> 33;
		h *= 0xc4ceb9fe1a85ec53L;
		h ^= h >>> 33;
		return h;
	}

	long hash(int x, int y, int z) {
		return mix(seed + x * 0x9E3779B97F4A7C15L + mix(y * 0xC2B2AE3D27D4EB4FL + z * 0x165667B19E3779F9L));
	}

	/** Uniform in [0, 1). */
	static double unit(long hash) {
		return (hash >>> 11) * 0x1.0p-53;
	}

	double random(int x, int y, int z) {
		return unit(hash(x, y, z));
	}

	private static double fade(double t) {
		return t * t * t * (t * (t * 6 - 15) + 10);
	}

	private double corner2(int ix, int iy, double dx, double dy) {
		long h = hash(ix, iy, 0);
		double diagonal = 0.7071067811865476;
		return switch ((int) (h & 7)) {
			case 0 -> dx;
			case 1 -> -dx;
			case 2 -> dy;
			case 3 -> -dy;
			case 4 -> (dx + dy) * diagonal;
			case 5 -> (dx - dy) * diagonal;
			case 6 -> (dy - dx) * diagonal;
			default -> (-dx - dy) * diagonal;
		};
	}

	/** Gradient noise, roughly in [-1, 1]. */
	double at(double x, double y) {
		int ix = (int) Math.floor(x);
		int iy = (int) Math.floor(y);
		double dx = x - ix;
		double dy = y - iy;
		double u = fade(dx);
		double v = fade(dy);
		double top = lerp(u, corner2(ix, iy, dx, dy), corner2(ix + 1, iy, dx - 1, dy));
		double bottom = lerp(u, corner2(ix, iy + 1, dx, dy - 1), corner2(ix + 1, iy + 1, dx - 1, dy - 1));
		return lerp(v, top, bottom) * 1.5;
	}

	/** The same in three dimensions, from values at whole numbers. Coarser, but quick. */
	double at3(double x, double y, double z) {
		int ix = (int) Math.floor(x);
		int iy = (int) Math.floor(y);
		int iz = (int) Math.floor(z);
		double u = fade(x - ix);
		double v = fade(y - iy);
		double w = fade(z - iz);
		double low = lerp(w, lerp(u, random(ix, iy, iz), random(ix + 1, iy, iz)), lerp(u, random(ix, iy, iz + 1), random(ix + 1, iy, iz + 1)));
		double high = lerp(w, lerp(u, random(ix, iy + 1, iz), random(ix + 1, iy + 1, iz)), lerp(u, random(ix, iy + 1, iz + 1), random(ix + 1, iy + 1, iz + 1)));
		return 2 * lerp(v, low, high) - 1;
	}

	double fbm(double x, double y, int octaves) {
		double sum = 0;
		double amplitude = 1;
		double total = 0;
		for (int i = 0; i < octaves; i++) {
			sum += amplitude * at(x + i * 37.7, y - i * 91.3);
			total += amplitude;
			amplitude *= 0.5;
			x *= 2;
			y *= 2;
		}
		return sum / total;
	}

	/** Sharp crests, in [0, 1]. */
	double ridge(double x, double y, int octaves) {
		double sum = 0;
		double amplitude = 1;
		double total = 0;
		for (int i = 0; i < octaves; i++) {
			double n = 1 - Math.min(1, Math.abs(at(x + i * 53.1, y + i * 17.9)) * 1.4);
			sum += amplitude * n * n;
			total += amplitude;
			amplitude *= 0.5;
			x *= 2;
			y *= 2;
		}
		return sum / total;
	}

	static double lerp(double t, double a, double b) {
		return a + t * (b - a);
	}

	static double clamp(double v, double lo, double hi) {
		return v < lo ? lo : Math.min(v, hi);
	}

	/** 0 below lo, 1 above hi, smooth in between. */
	static double smooth(double v, double lo, double hi) {
		double t = clamp((v - lo) / (hi - lo), 0, 1);
		return t * t * (3 - 2 * t);
	}
}
