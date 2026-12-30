package io.github.gwmandrona.dfworlds.ship;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The way from one place on board to another, over stairs but not up ladders. */
final class DeckPath {
	private static final double UP = 1.01, DOWN = 2.1;

	private DeckPath() {}

	private static long key(int x, int z) { return (long) x << 32 | z & 0xFFFFFFFFL; }

	/** The places to walk through, or an empty list if there is no way. */
	static List<Vec3> find(Hull hull, Vec3 from, Vec3 to) {
		Map<Long, List<Vec3>> columns = new HashMap<>();
		for (Vec3 stand : hull.stands()) columns.computeIfAbsent(key(Mth.floor(stand.x), Mth.floor(stand.z)), k -> new java.util.ArrayList<>()).add(stand);
		Vec3 start = nearest(hull, from), goal = nearest(hull, to);
		if (start == null || goal == null) return List.of();
		Map<Vec3, Vec3> cameFrom = new HashMap<>();
		ArrayDeque<Vec3> next = new ArrayDeque<>(List.of(start));
		cameFrom.put(start, start);
		while (!next.isEmpty()) {
			Vec3 at = next.poll();
			if (at.equals(goal)) {
				LinkedList<Vec3> path = new LinkedList<>();
				for (Vec3 step = goal; !step.equals(start); step = cameFrom.get(step)) path.addFirst(step);
				return path;
			}
			int x = Mth.floor(at.x), z = Mth.floor(at.z);
			for (int side = 0; side < 4; side++) {
				int dx = side == 0 ? 1 : side == 1 ? -1 : 0, dz = side == 2 ? 1 : side == 3 ? -1 : 0;
				for (Vec3 there : columns.getOrDefault(key(x + dx, z + dz), List.of())) {
					double up = there.y - at.y;
					if (up <= UP && up >= -DOWN && cameFrom.putIfAbsent(there, at) == null) next.add(there);
				}
			}
		}
		return List.of();
	}

	private static Vec3 nearest(Hull hull, Vec3 to) {
		Vec3 best = null;
		double least = 9;
		for (Vec3 stand : hull.stands()) {
			double away = Math.hypot(stand.x - to.x, stand.z - to.z) + Math.abs(stand.y - to.y) * 1.5;
			if (away < least) {
				least = away;
				best = stand;
			}
		}
		return best;
	}
}
