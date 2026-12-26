package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Rampart;
import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import java.util.ArrayList;
import java.util.List;

/**
 * A square wall around a town, one block thick, that follows the ground. Two streets lead out on every side, through
 * gateways without doors. Coordinates are from the centre of the site.
 */
public final class TownWall {
	private static final int CELL = TownPlan.CELL;
	/** Blocks above the highest ground beside it. */
	static final int HEIGHT = 4;
	/** Half the width of a gateway, whose posts stand just outside. */
	private static final int GATE = 2;
	/** Blocks along the wall that are built, or fall, together. */
	private static final int STRETCH = 16;
	private static final int PILLARS = 8;

	private TownWall() {}

	@FunctionalInterface
	public interface Sink {
		/** Height is absolute, like that of the ground. */
		void set(int x, int y, int z, Builder.Part part);
	}

	/** Blocks from the centre to a wall that has room for this many rings of plots within. */
	public static int reach(int rings) { return rings * CELL + CELL / 2 + 5; }

	/** How many stretches a wall has. */
	public static int stretches(int rings) { return 4 * perSide(rings); }

	private static int perSide(int rings) { return (2 * reach(rings) + STRETCH) / STRETCH; }

	/** @param along blocks from the middle of one side */
	private static boolean isGate(int along) { return Math.abs(Math.abs(along) - CELL / 2) <= GATE; }

	/**
	 * One stretch of wall, from the ground up.
	 *
	 * @param ground the highest solid block in each column
	 * @param dry    the same, or the water above it. There is no wall where it is wet.
	 */
	public static void build(int rings, int stretch, boolean fallen, long seed, SurfaceHeight ground, SurfaceHeight dry, Sink sink) {
		int reach = reach(rings), side = stretch / perSide(rings), first = -reach + stretch % perSide(rings) * STRETCH;
		Builder.Wear wear = new Builder.Wear(fallen ? SiteFate.Kind.SACKED : SiteFate.Kind.STANDING, seed, HEIGHT + 1);
		// Two sides have the corners, and the other two end beside them.
		int last = Math.min(first + STRETCH - 1, side < 2 ? reach : reach - 1);
		for (int along = side < 2 ? first : Math.max(first, -reach + 1); along <= last; along++) {
			int x = xOf(side, along, reach), z = zOf(side, along, reach);
			if (dry.at(x, z) > ground.at(x, z)) continue;
			int foot = ground.at(x, z), top = foot;
			for (int beside = -1; beside <= 1; beside++) {
				for (int out = -1; out <= 1; out++) top = Math.max(top, ground.at(xOf(side, along + beside, reach + out), zOf(side, along + beside, reach + out)));
			}
			boolean post = Math.abs(Math.abs(along) - CELL / 2) == GATE + 1 || Math.abs(along) == reach || Math.floorMod(along, PILLARS) == 0 && Math.abs(along) > CELL;
			top += HEIGHT + (post ? 1 : 0);
			for (int y = foot + 1; y <= top; y++) {
				if (isGate(along)) {
					// Only the arch above the way through.
					if (y == foot + HEIGHT) sink.set(x, y, z, fallen ? Builder.Part.AIR : Builder.Part.CORNER);
					continue;
				}
				Builder.Part part = post ? Builder.Part.CORNER : y - foot <= 2 ? Builder.Part.FOUNDATION : Builder.Part.WALL;
				sink.set(x, y, z, wear.apply(x, Math.min(y - foot, HEIGHT + 1), z, part));
			}
			// Teeth along the top, for those who stand guard.
			if (!isGate(along) && !post && !fallen && Math.floorMod(along, 2) == 0) sink.set(x, top + 1, z, Builder.Part.FOUNDATION);
		}
	}

	/** The same for a people that builds in the way of today. */
	public static void build(Look look, int rings, int stretch, boolean fallen, SurfaceHeight ground, SurfaceHeight dry, Rampart.Sink sink) {
		int reach = reach(rings), side = stretch / perSide(rings), first = -reach + stretch % perSide(rings) * STRETCH;
		int last = Math.min(first + STRETCH - 1, side < 2 ? reach : reach - 1);
		if (first <= last) Rampart.build(look, side, first, last, reach, CELL / 2, GATE, fallen, ground, dry, sink);
	}

	private static int xOf(int side, int along, int reach) { return switch (side) { case 0, 1 -> along; case 2 -> -reach; default -> reach; }; }

	private static int zOf(int side, int along, int reach) { return switch (side) { case 0 -> -reach; case 1 -> reach; default -> along; }; }

	/** The middle of each gateway, as x and z. */
	public static List<int[]> gates(int rings) {
		int reach = reach(rings);
		List<int[]> gates = new ArrayList<>();
		for (int side = 0; side < 4; side++) {
			for (int street = -1; street <= 1; street += 2) gates.add(new int[] {xOf(side, street * CELL / 2, reach), zOf(side, street * CELL / 2, reach)});
		}
		return gates;
	}

	/**
	 * The next place to make for on the way from one point to another, because nobody walks through a wall. That is one
	 * side of a gateway and then the other. Null if the wall is not in the way.
	 */
	public static int[] detour(int rings, int fromX, int fromZ, int toX, int toZ) {
		int reach = reach(rings);
		boolean inside = isInside(reach, fromX, fromZ);
		if (inside == isInside(reach, toX, toZ)) return null;
		int[] best = null;
		double shortest = Double.MAX_VALUE;
		for (int[] gate : gates(rings)) {
			double way = Math.hypot(gate[0] - fromX, gate[1] - fromZ) + Math.hypot(gate[0] - toX, gate[1] - toZ);
			if (way < shortest) {
				shortest = way;
				best = gate;
			}
		}
		boolean eastWest = Math.abs(best[0]) == reach;
		int across = eastWest ? fromZ - best[1] : fromX - best[0], off = eastWest ? Math.abs(fromX - best[0]) : Math.abs(fromZ - best[1]);
		boolean through = Math.abs(across) <= GATE && off <= 6;
		// Out of the way of the posts first, and then past them.
		int goal = reach + (inside != through ? -4 : 4);
		return eastWest ? new int[] {Integer.signum(best[0]) * goal, best[1]} : new int[] {best[0], Integer.signum(best[1]) * goal};
	}

	private static boolean isInside(int reach, int x, int z) { return Math.max(Math.abs(x), Math.abs(z)) <= reach; }
}
