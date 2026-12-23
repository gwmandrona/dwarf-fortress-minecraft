package io.github.gwmandrona.dfworlds.terrain;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;

/** Works out, per tile, where water stands and which way rivers run. World_map.csv only says which tiles connect. */
final class Hydrology {
	/** Block Y of the tile's nominal ground, before generated detail. */
	final double[] ground;
	/** Lake surface Y per lake tile, or Integer.MIN_VALUE. */
	final int[] lakeLevel;
	/** River surface Y per river tile, never rising downstream, or NaN. */
	final double[] riverLevel;
	/** Direction bit of the downstream neighbour, 0 at a river's end. */
	final int[] downstream;
	/** Number of river tiles draining through this one, a stand-in for flow where the export has none. */
	final int[] drained;

	Hydrology(TerrainInput in) {
		int n = in.width * in.height;
		ground = new double[n];
		for (int i = 0; i < n; i++) {
			ground[i] = elevationToY(in.elevation[i], in.isOcean(i));
		}
		lakeLevel = lakes(in);
		riverLevel = new double[n];
		downstream = new int[n];
		drained = new int[n];
		rivers(in);
	}

	/** DF elevations: 0-99 ocean, 100-149 ordinary land, 150 and up mountain (df-structures, region_map_entry). */
	static double elevationToY(int elevation, boolean ocean) {
		if (ocean) {
			double depth = Noise.clamp((100 - elevation) / 100.0, 0, 1);
			return DfTerrain.SEA_LEVEL - 4 - 38 * depth;
		}
		if (elevation < 150) {
			return 65 + Math.max(0, elevation - 100) * 0.9;
		}
		return 110 + 130 * (1 - Math.exp(-(elevation - 150) / 70.0));
	}

	private int[] lakes(TerrainInput in) {
		int[] level = new int[ground.length];
		Arrays.fill(level, Integer.MIN_VALUE);
		boolean[] seen = new boolean[ground.length];
		for (int start = 0; start < ground.length; start++) {
			if (seen[start] || !in.isLake(start)) {
				continue;
			}
			List<Integer> lake = new ArrayList<>();
			ArrayDeque<Integer> queue = new ArrayDeque<>();
			queue.add(start);
			seen[start] = true;
			double lowest = Double.MAX_VALUE;
			while (!queue.isEmpty()) {
				int i = queue.poll();
				lake.add(i);
				lowest = Math.min(lowest, ground[i]);
				for (int dy = -1; dy <= 1; dy++) {
					for (int dx = -1; dx <= 1; dx++) {
						int x = i % in.width + dx;
						int y = i / in.width + dy;
						if (!in.inside(x, y)) {
							continue;
						}
						int j = in.index(x, y);
						if (in.isLake(j)) {
							if (!seen[j]) {
								seen[j] = true;
								queue.add(j);
							}
						} else {
							// A lake that touches the sea stands level with it.
							lowest = Math.min(lowest, in.isOcean(j) ? DfTerrain.SEA_LEVEL : ground[j]);
						}
					}
				}
			}
			int surface = Math.max(DfTerrain.SEA_LEVEL, (int) Math.floor(lowest) - 1);
			for (int i : lake) {
				level[i] = surface;
			}
		}
		return level;
	}

	private void rivers(TerrainInput in) {
		Arrays.fill(riverLevel, Double.NaN);
		int n = ground.length;
		boolean[] reached = new boolean[n];
		List<Integer> order = new ArrayList<>();
		PriorityQueue<Integer> frontier = new PriorityQueue<>((a, b) -> {
			int byHeight = Double.compare(ground[a], ground[b]);
			return byHeight != 0 ? byHeight : Integer.compare(a, b);
		});
		// Rivers end in the sea or off the map edge.
		for (int i = 0; i < n; i++) {
			if (in.riverDirs[i] == 0) {
				continue;
			}
			int offMap = 0;
			for (int[] next : in.neighbours(i, in.riverDirs[i])) {
				if (next[1] < 0) {
					offMap = next[0];
				}
			}
			if (in.isOcean(i) || offMap != 0) {
				reached[i] = true;
				downstream[i] = in.isOcean(i) ? 0 : offMap;
				frontier.add(i);
			}
		}
		flood(in, frontier, reached, order);
		// Anything left has no outlet, such as a river into a closed lake: drain it to its lowest tile.
		while (true) {
			int lowest = -1;
			for (int i = 0; i < n; i++) {
				if (in.riverDirs[i] != 0 && !reached[i] && (lowest < 0 || ground[i] < ground[lowest])) {
					lowest = i;
				}
			}
			if (lowest < 0) {
				break;
			}
			reached[lowest] = true;
			frontier.add(lowest);
			flood(in, frontier, reached, order);
		}

		for (int i : order) {
			riverLevel[i] = in.isOcean(i) ? DfTerrain.SEA_LEVEL
					: lakeLevel[i] != Integer.MIN_VALUE ? lakeLevel[i]
					: Math.max(DfTerrain.SEA_LEVEL, ground[i] - 2);
			drained[i] = 1;
		}
		for (int k = order.size() - 1; k >= 0; k--) {
			int i = order.get(k);
			int down = downTile(in, i);
			if (down >= 0) {
				drained[down] += drained[i];
				if (lakeLevel[down] == Integer.MIN_VALUE && !in.isOcean(down)) {
					riverLevel[down] = Math.min(riverLevel[down], riverLevel[i]);
				}
			}
		}
		for (int i : order) {
			int down = downTile(in, i);
			if (down >= 0 && lakeLevel[i] == Integer.MIN_VALUE) {
				riverLevel[i] = Math.max(riverLevel[i], riverLevel[down]);
			}
		}
	}

	private void flood(TerrainInput in, PriorityQueue<Integer> frontier, boolean[] reached, List<Integer> order) {
		while (!frontier.isEmpty()) {
			int i = frontier.poll();
			order.add(i);
			for (int[] next : in.neighbours(i, in.riverDirs[i])) {
				int j = next[1];
				if (j >= 0 && !reached[j]) {
					reached[j] = true;
					downstream[j] = TerrainInput.opposite(next[0]);
					frontier.add(j);
				}
			}
		}
	}

	int downTile(TerrainInput in, int i) {
		int dir = downstream[i];
		if (dir == 0) {
			return -1;
		}
		int x = i % in.width + TerrainInput.dx(dir);
		int y = i / in.width + TerrainInput.dy(dir);
		return in.inside(x, y) ? in.index(x, y) : -1;
	}
}
