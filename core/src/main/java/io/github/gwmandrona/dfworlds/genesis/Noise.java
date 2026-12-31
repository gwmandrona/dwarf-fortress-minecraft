package io.github.gwmandrona.dfworlds.genesis;

import java.util.Random;

/** Smooth noise over the map. It uses nothing that differs between computers, so a seed gives the same world everywhere. */
final class Noise {
	private static final int GRID = 64;

	private final double[] values = new double[GRID * GRID];

	Noise(Random dice) {
		for (int i = 0; i < values.length; i++) values[i] = dice.nextDouble();
	}

	private double point(int x, int y) { return values[Math.floorMod(y, GRID) * GRID + Math.floorMod(x, GRID)]; }

	/** From 0 to 1. */
	private double single(double x, double y) {
		int left = (int) Math.floor(x), top = (int) Math.floor(y);
		double u = ease(x - left), v = ease(y - top);
		double high = point(left, top) * (1 - u) + point(left + 1, top) * u;
		double low = point(left, top + 1) * (1 - u) + point(left + 1, top + 1) * u;
		return high * (1 - v) + low * v;
	}

	private static double ease(double t) { return t * t * t * (t * (t * 6 - 15) + 10); }

	/** From 0 to 1, with finer and finer detail. @param size of the largest shapes, in tiles */
	double at(double x, double y, double size, int octaves) {
		double sum = 0, weight = 1, all = 0, scale = 1 / size;
		for (int i = 0; i < octaves; i++) {
			sum += weight * single(x * scale + 17.3 * i, y * scale + 5.7 * i);
			all += weight;
			weight /= 2;
			scale *= 2;
		}
		return sum / all;
	}

	/** Close to 1 along winding lines, and lower the further from them. */
	double ridge(double x, double y, double size, int octaves) { return 1 - Math.abs(at(x, y, size, octaves) - 0.5) * 2; }
}
