package io.github.gwmandrona.dfworlds.terrain;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/** Small streams that rise in the mountains and run down to the nearest river, lake or sea. Exports only list the great rivers. */
final class Brooks {
	private static final int LONGEST = 14;
	/** So little water makes the narrowest river there is. */
	private static final int FLOW = 900;

	private Brooks() {
	}

	/** Adds them to the rivers of the export. None goes near a tile that is {@code taken}. */
	static void add(TerrainInput in, IntPredicate taken, long seed) {
		Noise dice = new Noise(seed);
		boolean flows = false;
		for (int flow : in.riverFlow) {
			flows |= flow > 0;
		}
		for (int i = 0; i < in.biome.length; i++) {
			if (BiomeTraits.kind(in.biomeAt(i)) != BiomeTraits.Kind.MOUNTAIN || in.peak[i] != 0 || in.riverDirs[i] != 0 || taken.test(i)
				|| dice.random(i % in.width, i / in.width, 1) > 0.45 || isBesideRiver(in, i)) {
				continue;
			}
			List<Integer> way = way(in, i, taken);
			for (int k = 0; k + 1 < way.size(); k++) {
				int from = way.get(k);
				int to = way.get(k + 1);
				int dir = to == from + 1 ? TerrainInput.EAST : to == from - 1 ? TerrainInput.WEST : to > from ? TerrainInput.SOUTH : TerrainInput.NORTH;
				in.riverDirs[from] |= dir;
				in.riverDirs[to] |= TerrainInput.opposite(dir);
				if (flows) {
					in.riverFlow[from] = FLOW;
				}
			}
		}
	}

	private static boolean isBesideRiver(TerrainInput in, int tile) {
		return in.neighbours(tile, 15).stream().anyMatch(next -> next[1] >= 0 && in.riverDirs[next[1]] != 0);
	}

	/** From tile to tile, always down, until there is water. Empty if it would end in a hollow. */
	private static List<Integer> way(TerrainInput in, int spring, IntPredicate taken) {
		List<Integer> way = new ArrayList<>(List.of(spring));
		int at = spring;
		while (way.size() < LONGEST) {
			int best = -1;
			for (int[] next : in.neighbours(at, 15)) {
				int j = next[1];
				if (j < 0 || way.contains(j) || in.elevation[j] > in.elevation[at]) continue;
				boolean wet = in.riverDirs[j] != 0 || in.isLake(j) || in.isOcean(j);
				if (wet) {
					way.add(j);
					return way;
				}
				if (!taken.test(j) && in.peak[j] == 0 && (best < 0 || in.elevation[j] < in.elevation[best])) {
					best = j;
				}
			}
			if (best < 0) {
				return List.of();
			}
			way.add(best);
			at = best;
		}
		return List.of();
	}
}
