package io.github.gwmandrona.dfworlds.terrain;

import java.util.ArrayList;
import java.util.List;

/** Rivers or roads as smooth curves through tiles. Positions are in tiles; tile (3, 5) covers 3..4 by 5..6. */
final class PathNetwork {
	private static final int STEPS = 10;

	/** The point on the network whose edge is nearest. Distance is in blocks, to the middle of the river or road. */
	static final class Hit {
		double distance = Double.MAX_VALUE;
		double level;
		double halfWidth;
		/** Highest water close to the bank, which can belong to another arm than the nearest one. */
		double bankLevel = Double.NEGATIVE_INFINITY;

		boolean found() {
			return distance != Double.MAX_VALUE;
		}
	}

	private final TerrainInput in;
	private final Noise noise;
	private final double blocksPerTile;
	/** Per tile, segments of 7 doubles: x1, y1, x2, y2, level1, level2, half width. */
	private final double[][] segments;

	private PathNetwork(TerrainInput in, Noise noise, double blocksPerTile) {
		this.in = in;
		this.noise = noise;
		this.blocksPerTile = blocksPerTile;
		segments = new double[in.width * in.height][];
	}

	static PathNetwork rivers(TerrainInput in, Hydrology water, long seed, int blocksPerTile) {
		PathNetwork net = new PathNetwork(in, new Noise(seed), blocksPerTile);
		for (int i = 0; i < net.segments.length; i++) {
			if (in.riverDirs[i] == 0 || Double.isNaN(water.riverLevel[i])) {
				continue;
			}
			List<double[]> out = new ArrayList<>();
			double own = water.riverLevel[i];
			double[] centre = net.centre(i, 0.12);
			double[] exit = water.downstream[i] == 0 ? null : net.edge(i, water.downstream[i], 0.22);
			int down = water.downTile(in, i);
			double exitLevel = down < 0 ? own : (own + water.riverLevel[down]) / 2;
			double width = net.halfWidth(water, i);
			boolean source = true;
			for (int[] next : in.neighbours(i, in.riverDirs[i])) {
				int j = next[1];
				if (next[0] == water.downstream[i] || j < 0 || water.downTile(in, j) != i) {
					continue;
				}
				source = false;
				double[] entry = net.edge(i, next[0], 0.22);
				double entryLevel = (water.riverLevel[j] + own) / 2;
				double entryWidth = net.halfWidth(water, j);
				if (exit == null) {
					curve(out, entry, next[0], centre, 0, entryLevel, own, own, entryWidth, width);
				} else {
					curve(out, entry, next[0], exit, water.downstream[i], entryLevel, own, exitLevel, entryWidth, width);
				}
			}
			if (source && exit != null) {
				curve(out, centre, 0, exit, water.downstream[i], own, own, exitLevel, 1.2, width);
			}
			net.segments[i] = flatten(out);
		}
		return net;
	}

	static PathNetwork roads(TerrainInput in, long seed, int blocksPerTile) {
		PathNetwork net = new PathNetwork(in, new Noise(seed), blocksPerTile);
		for (int i = 0; i < net.segments.length; i++) {
			if (in.roadDirs[i] == 0) {
				continue;
			}
			List<double[]> out = new ArrayList<>();
			List<int[]> sides = in.neighbours(i, in.roadDirs[i]);
			double[] centre = net.centre(i, 0);
			if (sides.size() == 2) {
				int from = sides.get(0)[0];
				int to = sides.get(1)[0];
				curve(out, net.edge(i, from, 0.15), from, net.edge(i, to, 0.15), to, 0, 0, 0, 2, 2);
			} else {
				for (int[] side : sides) {
					curve(out, net.edge(i, side[0], 0.15), side[0], centre, 0, 0, 0, 0, 2, 2);
				}
			}
			net.segments[i] = flatten(out);
		}
		return net;
	}

	/** Rivers are as many blocks wide as they are tiles wide in a fortress, from 4 for a stream to 47. */
	private double halfWidth(Hydrology water, int tile) {
		int flow = in.riverFlow[tile];
		if (flow > 0) {
			// From the notes on world_river in df-structures.
			return Noise.clamp(flow / 40000.0 * 46 + 1, 4, 47) / 2;
		}
		return Math.min(9, 1.5 + 0.8 * Math.sqrt(water.drained[tile])) * Math.sqrt(blocksPerTile / 128.0);
	}

	private double[] centre(int i, double jitter) {
		int x = i % in.width;
		int y = i / in.width;
		return new double[] {
			x + 0.5 + (noise.random(x, y, 1) - 0.5) * 2 * jitter,
			y + 0.5 + (noise.random(x, y, 2) - 0.5) * 2 * jitter};
	}

	/** Where the path crosses this side of the tile. Both tiles sharing the side compute the same point. */
	private double[] edge(int i, int dir, double jitter) {
		int x = i % in.width;
		int y = i / in.width;
		if (dir == TerrainInput.WEST || dir == TerrainInput.EAST) {
			int line = dir == TerrainInput.EAST ? x + 1 : x;
			return new double[] {line, y + 0.5 + (noise.random(line, y, 3) - 0.5) * 2 * jitter};
		}
		int line = dir == TerrainInput.SOUTH ? y + 1 : y;
		return new double[] {x + 0.5 + (noise.random(x, line, 4) - 0.5) * 2 * jitter, line};
	}

	/**
	 * A cubic curve from a to b. Each end is a tile side, crossed at a right angle so the neighbouring tile's curve
	 * carries straight on, or the middle of the tile (direction 0), approached from the other end.
	 */
	private static void curve(List<double[]> out, double[] a, int dirA, double[] b, int dirB,
			double levelA, double levelMid, double levelB, double widthA, double widthB) {
		double handle = 0.4;
		double[] c = {a[0] - TerrainInput.dx(dirA) * handle, a[1] - TerrainInput.dy(dirA) * handle};
		double[] d = {b[0] - TerrainInput.dx(dirB) * handle, b[1] - TerrainInput.dy(dirB) * handle};
		double px = a[0];
		double py = a[1];
		double pl = levelA;
		for (int s = 1; s <= STEPS; s++) {
			double t = (double) s / STEPS;
			double u = 1 - t;
			double x = u * u * u * a[0] + 3 * u * u * t * c[0] + 3 * u * t * t * d[0] + t * t * t * b[0];
			double y = u * u * u * a[1] + 3 * u * u * t * c[1] + 3 * u * t * t * d[1] + t * t * t * b[1];
			double level = t < 0.5 ? Noise.lerp(t * 2, levelA, levelMid) : Noise.lerp(t * 2 - 1, levelMid, levelB);
			out.add(new double[] {px, py, x, y, pl, level, Noise.lerp(t, widthA, widthB)});
			px = x;
			py = y;
			pl = level;
		}
	}

	private static double[] flatten(List<double[]> parts) {
		double[] flat = new double[parts.size() * 7];
		for (int i = 0; i < parts.size(); i++) {
			System.arraycopy(parts.get(i), 0, flat, i * 7, 7);
		}
		return flat;
	}

	Hit nearest(double u, double v) {
		return nearest(u, v, 2);
	}

	/** With the highest water within this many blocks of a bank. */
	Hit nearest(double u, double v, int margin) {
		Hit hit = new Hit();
		double best = Double.MAX_VALUE;
		int tileX = (int) Math.floor(u);
		int tileY = (int) Math.floor(v);
		for (int y = Math.max(0, tileY - 1); y <= Math.min(in.height - 1, tileY + 1); y++) {
			for (int x = Math.max(0, tileX - 1); x <= Math.min(in.width - 1, tileX + 1); x++) {
				double[] s = segments[y * in.width + x];
				if (s == null) {
					continue;
				}
				for (int k = 0; k < s.length; k += 7) {
					double dx = s[k + 2] - s[k];
					double dy = s[k + 3] - s[k + 1];
					double length = dx * dx + dy * dy;
					double t = length == 0 ? 0
							: Noise.clamp(((u - s[k]) * dx + (v - s[k + 1]) * dy) / length, 0, 1);
					double ex = s[k] + t * dx - u;
					double ey = s[k + 1] + t * dy - v;
					double d = ex * ex + ey * ey;
					double level = Noise.lerp(t, s[k + 4], s[k + 5]);
					double reach = (s[k + 6] + margin) / blocksPerTile;
					if (d < reach * reach) {
						hit.bankLevel = Math.max(hit.bankLevel, Math.max(s[k + 4], s[k + 5]));
					}
					// By edge, so that a brook joining a wide river does not leave dry land inside it.
					double middle = Math.sqrt(d) * blocksPerTile;
					if (middle - s[k + 6] < best) {
						best = middle - s[k + 6];
						hit.distance = middle;
						hit.level = level;
						hit.halfWidth = s[k + 6];
					}
				}
			}
		}
		return hit;
	}
}
