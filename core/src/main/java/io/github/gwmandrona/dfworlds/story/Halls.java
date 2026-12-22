package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.story.Builder.Part;
import io.github.gwmandrona.dfworlds.story.Builder.Sink;
import io.github.gwmandrona.dfworlds.story.TownPlan.Plot;
import io.github.gwmandrona.dfworlds.story.TownPlan.Use;

/**
 * Carves a dwarven settlement into the rock: a great hall under the gate, passages on a grid, and a room for every plot.
 * Coordinates are relative to the centre of the site, with y 0 as the floor of the halls.
 */
public final class Halls {
	/** Rock left above the ceiling of the great hall, at the lowest ground around. */
	public static final int DEPTH = 12;
	static final int GREAT_HALL_HEIGHT = 8;
	private static final int PASSAGE_HEIGHT = 4;
	private static final int ROOM_HEIGHT = 6;
	private static final int HOME_HEIGHT = 4;
	private static final int CELL = TownPlan.CELL;
	private static final int GREAT_HALL = TownPlan.MAX_WIDTH / 2;

	private Halls() {}

	/** @param drop blocks from the gate's floor down to the floor of the halls, at least {@link #GREAT_HALL_HEIGHT} */
	public static void carve(TownPlan plan, int drop, Sink sink) {
		boolean ruined = plan.fate().kind().ruined();
		passages(reach(plan), ruined, sink);
		box(0, 0, GREAT_HALL, GREAT_HALL, GREAT_HALL_HEIGHT, sink);
		for (int side = -1; side <= 1; side += 2) {
			for (int across = -1; across <= 1; across++) {
				for (int y = 1; y < PASSAGE_HEIGHT; y++) {
					sink.set(side * GREAT_HALL, y, across, Part.AIR);
					sink.set(across, y, side * GREAT_HALL, Part.AIR);
				}
				if (!ruined) sink.set(side * 4, GREAT_HALL_HEIGHT - 1, across * 4, Part.LIGHT);
			}
		}
		for (Plot plot : plan.plots()) {
			if (plot.use() != Use.GATE) room(plot, plan, sink);
		}
		stair(drop, ruined, sink);
	}

	/** Blocks from the centre to the outer wall of the outermost passage. */
	static int reach(TownPlan plan) {
		int rings = plan.plots().stream().mapToInt(p -> Math.max(Math.abs(p.x()), Math.abs(p.z())) / CELL).max().orElse(1);
		return rings * CELL + CELL / 2 + 2;
	}

	/** Passages three wide run between the rows of rooms, lined with stone so that no water or gravel gets in. */
	private static void passages(int reach, boolean ruined, Sink sink) {
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				int offX = Math.abs(Math.floorMod(x, CELL) - CELL / 2), offZ = Math.abs(Math.floorMod(z, CELL) - CELL / 2);
				int nearest = Math.min(offX, offZ);
				if (nearest > 2) continue;
				// The outermost line of blocks is always wall, so the passages end instead of opening into rock.
				boolean open = nearest <= 1 && Math.max(Math.abs(x), Math.abs(z)) < reach;
				sink.set(x, 0, z, open ? Part.FLOOR : Part.WALL);
				for (int y = 1; y < PASSAGE_HEIGHT; y++) sink.set(x, y, z, open ? Part.AIR : Part.WALL);
				sink.set(x, PASSAGE_HEIGHT, z, Part.WALL);
				if (!ruined && offX == 0 && offZ == 0) sink.set(x, PASSAGE_HEIGHT - 1, z, Part.LIGHT);
			}
		}
	}

	private static void room(Plot plot, TownPlan plan, Sink sink) {
		int hx = plot.width() / 2, hz = plot.depth() / 2, height = plot.use() == Use.HOME ? HOME_HEIGHT : ROOM_HEIGHT;
		SiteFate.Kind fate = plan.fate().kind();
		Sink local = (x, y, z, part) -> sink.set(plot.x() + x, y, plot.z() + z, part);
		box(plot.x(), plot.z(), hx, hz, height, sink);
		if (fate.ruined()) {
			Builder.Wear wear = new Builder.Wear(fate, plan.siteId() * 31L + plot.x() * 1_009L + plot.z(), height);
			for (int x = -hx; x <= hx; x++) {
				for (int z = -hz; z <= hz; z++) {
					boolean edge = Math.abs(x) == hx || Math.abs(z) == hz;
					for (int y = 1; edge && y < height; y++) {
						Part worn = wear.apply(x, y, z, Part.WALL);
						// Rock stands behind these walls, so they are marked but never opened.
						if (worn != Part.AIR) local.set(x, y, z, worn);
					}
					if (!edge && x != 0 && wear.chance(x, 1, z, 4) < 0.1) local.set(x, 1, z, Part.RUBBLE);
				}
			}
		}
		Builder.furnish(plot, hx, hz, height - 1, fate, local);
		// A doorway in the south wall, and a short way from it to the passage.
		int passage = CELL / 2 - 1;
		for (int z = hz; z < passage; z++) {
			for (int x = -1; x <= 1; x++) {
				if (z > hz) {
					for (int y = 0; y <= 3; y++) local.set(x, y, z, y == 0 ? Part.FLOOR : x == 0 && y < 3 ? Part.AIR : Part.WALL);
				}
			}
		}
		local.set(0, 1, hz, fate.ruined() ? Part.AIR : Part.DOOR);
		if (fate.ruined()) local.set(0, 2, hz, Part.AIR);
	}

	/** An empty room with a lined floor, walls and ceiling. */
	private static void box(int cx, int cz, int hx, int hz, int height, Sink sink) {
		for (int x = -hx; x <= hx; x++) {
			for (int z = -hz; z <= hz; z++) {
				boolean edgeX = Math.abs(x) == hx, edgeZ = Math.abs(z) == hz;
				for (int y = 0; y <= height; y++) {
					Part part = y == height ? Part.ROOF : edgeX && edgeZ ? Part.CORNER : edgeX || edgeZ ? Part.WALL
						: y == 0 ? Part.FLOOR : Part.AIR;
					sink.set(cx + x, y, cz + z, part);
				}
			}
		}
	}

	/** Digs the way down to the caverns. Call this after {@link #carve}, because it opens the end of a passage. */
	public static void descend(TownPlan plan, DeepStair way, Sink sink) {
		boolean ruined = plan.fate().kind().ruined();
		// Built as if it left the halls to the south, and mirrored if it does not.
		Sink out = way.side() > 0 ? sink : (x, y, z, part) -> sink.set(x, y, -z, part.mirrored());
		int start = reach(plan), end = start + way.length();
		for (int z = start; z <= end; z++) {
			for (int x = -2; x <= 2; x++) {
				boolean open = Math.abs(x) <= 1;
				out.set(way.line() + x, 0, z, open ? Part.FLOOR : Part.WALL);
				for (int y = 1; y < PASSAGE_HEIGHT; y++) out.set(way.line() + x, y, z, open ? Part.AIR : Part.WALL);
				out.set(way.line() + x, PASSAGE_HEIGHT, z, Part.WALL);
			}
			if (!ruined && (z - start) % 8 == 4) out.set(way.line(), PASSAGE_HEIGHT - 1, z, Part.LIGHT);
		}
		shaft(way.drop(), ruined, (x, y, z, part) -> out.set(way.line() + 2 + x, y, end + 4 + z, part));
	}

	/**
	 * A stair with a gate at the top, at (-2, -3), and a level platform at its foot. Relative to the middle of the stair
	 * and the floor of the halls.
	 */
	private static void shaft(int drop, boolean ruined, Sink sink) {
		int platform = DeepStair.PLATFORM;
		for (int x = -platform; x <= platform; x++) {
			for (int z = -platform; z <= platform; z++) {
				for (int y = 1; y <= DeepStair.UNEVEN; y++) sink.set(x, -drop - y, z, Part.FOUNDATION);
				sink.set(x, -drop, z, Part.FLOOR);
				for (int y = 1; y <= 3; y++) sink.set(x, y - drop, z, Part.AIR);
			}
		}
		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) {
				int ring = Math.max(Math.abs(x), Math.abs(z));
				for (int y = 1 - drop; y < PASSAGE_HEIGHT; y++) {
					boolean doorway = ring == 3 && y <= 3 - drop && Math.min(Math.abs(x), Math.abs(z)) <= 1;
					boolean lamp = !ruined && ring == 1 && (x == 0) != (z == 0) && Math.floorMod(y, 5) == 3;
					sink.set(x, y, z, ring == 2 || doorway ? Part.AIR : lamp ? Part.LAMP : Part.WALL);
				}
				sink.set(x, PASSAGE_HEIGHT, z, Part.WALL);
			}
		}
		winding(drop, (x, y, z, part) -> sink.set(x, y - drop, z, part));
		// Without this, a wrong step at the gate would be a fall down one whole turn of the stair.
		for (int y = 0; y < PASSAGE_HEIGHT; y++) sink.set(-2, y, -1, Part.WALL);
		// Monsters cannot open an iron gate, and nobody is left to shut it in a ruin.
		sink.set(-2, 0, -3, Part.FLOOR);
		sink.set(-2, 1, -3, ruined ? Part.AIR : Part.IRON_DOOR);
		if (ruined) {
			sink.set(-2, 2, -3, Part.AIR);
		} else {
			sink.set(-1, 2, -4, Part.BUTTON_NORTH);
			sink.set(-1, 2, -2, Part.BUTTON_SOUTH);
		}
	}

	/**
	 * A stair winding down around a pillar, from the gate's floor to the floor of the great hall.
	 * Each side of the square has three steps, and each corner is a landing.
	 */
	private static void stair(int drop, boolean ruined, Sink sink) {
		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) {
				int ring = Math.max(Math.abs(x), Math.abs(z));
				if (ring == 3) {
					for (int y = GREAT_HALL_HEIGHT; y < drop; y++) sink.set(x, y, z, Part.WALL);
				} else if (ring == 2) {
					for (int y = 1; y <= drop; y++) sink.set(x, y, z, Part.AIR);
				} else {
					for (int y = 1; y < drop; y++) {
						boolean lamp = !ruined && (x == 0) != (z == 0) && y % 5 == 3;
						sink.set(x, y, z, lamp ? Part.LAMP : Part.WALL);
					}
					sink.set(x, drop, z, Part.FLOOR);
				}
				// A low wall around the stairwell, open only at the corner where the steps begin.
				boolean way = ring > 1 && x <= -2 && z <= -2 || ring == 2 && !(x == -2 && z == -1);
				if (!way) sink.set(x, drop + 1, z, Part.WALL);
			}
		}
		winding(drop, sink);
	}

	/** Only the steps and landings, from (-2, drop, -2) down to y 0. */
	private static void winding(int drop, Sink sink) {
		int[][] way = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
		Part[] steps = {Part.STEP_WEST, Part.STEP_NORTH, Part.STEP_EAST, Part.STEP_SOUTH};
		int x = -2, z = -2, y = drop;
		sink.set(x, y, z, Part.FLOOR);
		for (int side = 0; y > 0; side = (side + 1) % 4) {
			for (int i = 0; i < 4 && y > 0; i++) {
				x += way[side][0];
				z += way[side][1];
				if (i < 3) sink.set(x, y--, z, steps[side]);
				else sink.set(x, y, z, Part.FLOOR);
			}
		}
	}
}
