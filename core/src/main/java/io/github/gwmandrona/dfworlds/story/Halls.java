package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Brick;
import io.github.gwmandrona.dfworlds.building.Decay;
import io.github.gwmandrona.dfworlds.building.Depths;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Rampart;
import io.github.gwmandrona.dfworlds.building.Stuff;
import io.github.gwmandrona.dfworlds.story.Builder.Part;
import io.github.gwmandrona.dfworlds.story.Builder.Sink;
import io.github.gwmandrona.dfworlds.story.TownPlan.Plot;
import io.github.gwmandrona.dfworlds.story.TownPlan.Use;
import java.util.Optional;
import java.util.function.Function;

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

	/**
	 * A part of a settlement that is damaged or repaired as a whole. Plots go by their place in the plan. Passages are cut
	 * into stretches, each around one crossing, so that one changed block does not count for all of them.
	 */
	public record Section(Kind kind, int x, int z) {
		public enum Kind { PLOT,
			/** A house above the halls, which can be right over a room of them. */
			COTTAGE,
			PASSAGE, GREAT_HALL, WAY_DOWN,
			/** The platform at the foot of the way down. It never changes, so what grows there from the cavern does not matter. */
			CAVERN }

		static final Section GREAT_HALL = new Section(Kind.GREAT_HALL, 0, 0);
		static final Section WAY_DOWN = new Section(Kind.WAY_DOWN, 0, 0);
		static final Section CAVERN = new Section(Kind.CAVERN, 0, 0);

		public static Section of(Plot plot) { return new Section(Kind.PLOT, plot.x(), plot.z()); }

		public static Section cottage(Plot plot) { return new Section(Kind.COTTAGE, plot.x(), plot.z()); }

		static Section passage(int x, int z) { return new Section(Kind.PASSAGE, Math.floorDiv(x, CELL), Math.floorDiv(z, CELL)); }
	}

	private Halls() {}

	/** @param drop blocks from the gate's floor down to the floor of the halls, at least {@link #GREAT_HALL_HEIGHT} */
	public static void carve(TownPlan plan, int drop, Sink sink) {
		carve(plan, drop, section -> sink);
	}

	/** The same with a sink for each section. Where two sections meet, the block belongs to whichever sets it last. */
	public static void carve(TownPlan plan, int drop, Function<Section, Sink> sinks) {
		SiteFate.Kind fate = plan.fate().kind();
		boolean ruined = fate.ruined();
		passages(plan, sinks);
		Sink sink = sinks.apply(Section.GREAT_HALL);
		box(0, 0, GREAT_HALL, GREAT_HALL, GREAT_HALL_HEIGHT, sink);
		if (ruined) wearGreatHall(new Builder.Wear(fate, plan.siteId() * 31L, GREAT_HALL_HEIGHT), sink);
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
			if (plot.use() != Use.GATE) room(plot, plan, sinks.apply(Section.of(plot)));
		}
		stair(drop, ruined, GREAT_HALL_HEIGHT, sink);
	}

	/** What a {@link Sink} is for parts, for halls that are drawn. */
	public record Sinks(Function<Section, Sink> parts, Function<Section, Rampart.Sink> bricks) {}

	/** From the floor to the ceiling of the great hall. */
	public static int highest(TownPlan plan) { return plan.look() == null ? GREAT_HALL_HEIGHT : Depths.HIGH; }

	/**
	 * The same for halls with a {@link TownPlan#look}. Only what is within these bounds is drawn.
	 */
	public static void draw(TownPlan plan, int drop, int minX, int minZ, int maxX, int maxZ, Sinks sinks) {
		Look look = plan.look();
		Decay decay = Drawings.decay(plan.fate().kind());
		boolean ruined = plan.fate().kind().ruined();
		int reach = reach(plan);
		for (int x = Math.max(minX, -reach); x <= Math.min(maxX, reach); x++) {
			for (int z = Math.max(minZ, -reach); z <= Math.min(maxZ, reach); z++) {
				int offX = Math.abs(Math.floorMod(x, CELL) - CELL / 2), offZ = Math.abs(Math.floorMod(z, CELL) - CELL / 2);
				int nearest = Math.min(offX, offZ), ring = Math.max(Math.abs(x), Math.abs(z));
				if (nearest > 2 || ring < Depths.HALL) continue;
				Depths.passage(look, x, z, offX, offZ, nearest <= 1 && ring < reach, ruined, sinks.bricks().apply(Section.passage(x, z)));
			}
		}
		if (minX <= Depths.HALL && maxX >= -Depths.HALL && minZ <= Depths.HALL && maxZ >= -Depths.HALL) {
			Rampart.Sink sink = sinks.bricks().apply(Section.GREAT_HALL);
			Drawings.greatHall(look, ruined).each(sink::set);
			stair(drop, ruined, Depths.HIGH, sinks.parts().apply(Section.GREAT_HALL));
		}
		for (Plot plot : plan.plots()) {
			int hx = plot.width() / 2, hz = Math.max(CELL, plot.depth()) / 2;
			if (plot.use() == Use.GATE || plot.x() + hx < minX || plot.x() - hx > maxX || plot.z() + hz < minZ || plot.z() - hz > maxZ) continue;
			Rampart.Sink sink = sinks.bricks().apply(Section.of(plot));
			Drawings.room(plot, decay).each((x, y, z, brick) -> sink.set(plot.x() + x, y, plot.z() + z, brick));
			// A short way from the door to the passage. A trading hall reaches as far as the passages around it.
			for (int z = plot.depth() / 2 + 1; z < CELL / 2 - 1; z++) {
				for (int x = -1; x <= 1; x++) {
					for (int y = 0; y <= 3; y++) sink.set(plot.x() + x, y, plot.z() + z, Brick.of(y == 0 ? Stuff.FLOOR : x == 0 && y < 3 ? Stuff.AIR : Stuff.TRIM));
				}
			}
		}
	}

	/** True for everything {@link #carve} and {@link #descend} make, except the platform in the cavern. */
	public static boolean contains(TownPlan plan, int drop, Optional<DeepStair> wayDown, int x, int y, int z) {
		int ring = Math.max(Math.abs(x), Math.abs(z)), reach = reach(plan);
		if (y >= 0 && (ring <= reach && y <= highest(plan) || ring <= 3 && y <= drop + 1)) return true;
		if (wayDown.isEmpty() || y > PASSAGE_HEIGHT) return false;
		DeepStair way = wayDown.get();
		int out = z * way.side() - reach;
		return y >= 0 && Math.abs(x - way.line()) <= 2 && out >= 0 && out <= way.length()
			|| y >= -way.drop() && Math.abs(x - way.x()) <= 3 && Math.abs(out - way.length() - 4) <= 3;
	}

	/** Blocks from the centre to the outer wall of the outermost passage. */
	static int reach(TownPlan plan) {
		int rings = plan.plots().stream().mapToInt(p -> (Math.max(Math.abs(p.x()) + p.reachX(), Math.abs(p.z()) + p.reachZ()) + CELL / 2) / CELL).max().orElse(1);
		return rings * CELL + CELL / 2 + 2;
	}

	/** Passages three wide run between the rows of rooms, lined with stone so that no water or gravel gets in. */
	private static void passages(TownPlan plan, Function<Section, Sink> sinks) {
		int reach = reach(plan);
		boolean ruined = plan.fate().kind().ruined();
		Builder.Wear wear = new Builder.Wear(plan.fate().kind(), plan.siteId() * 31L, PASSAGE_HEIGHT);
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				int offX = Math.abs(Math.floorMod(x, CELL) - CELL / 2), offZ = Math.abs(Math.floorMod(z, CELL) - CELL / 2);
				int nearest = Math.min(offX, offZ);
				if (nearest > 2) continue;
				// The outermost line of blocks is always wall, so the passages end instead of opening into rock.
				boolean open = nearest <= 1 && Math.max(Math.abs(x), Math.abs(z)) < reach;
				Sink sink = sinks.apply(Section.passage(x, z));
				sink.set(x, 0, z, mark(wear, x, 0, z, open ? Part.FLOOR : Part.WALL));
				for (int y = 1; y < PASSAGE_HEIGHT; y++) sink.set(x, y, z, mark(wear, x, y, z, open ? Part.AIR : Part.WALL));
				sink.set(x, PASSAGE_HEIGHT, z, Part.WALL);
				// Never in the middle of a passage or in front of a door, so every room can still be reached.
				boolean aside = nearest == 1 && Math.floorMod(x, CELL) != 0 && Math.floorMod(z, CELL) != 0;
				if (ruined && open && aside && wear.chance(x, 1, z, 4) < 0.15) sink.set(x, 1, z, Part.RUBBLE);
				if (!ruined && offX == 0 && offZ == 0) sink.set(x, PASSAGE_HEIGHT - 1, z, Part.LIGHT);
			}
		}
	}

	private static void wearGreatHall(Builder.Wear wear, Sink sink) {
		for (int x = -GREAT_HALL; x <= GREAT_HALL; x++) {
			for (int z = -GREAT_HALL; z <= GREAT_HALL; z++) {
				int ring = Math.max(Math.abs(x), Math.abs(z)), across = Math.min(Math.abs(x), Math.abs(z));
				sink.set(x, 0, z, mark(wear, x, 0, z, ring < GREAT_HALL ? Part.FLOOR : across == GREAT_HALL ? Part.CORNER : Part.WALL));
				for (int y = 1; ring == GREAT_HALL && y < GREAT_HALL_HEIGHT; y++) {
					sink.set(x, y, z, mark(wear, x, y, z, across == GREAT_HALL ? Part.CORNER : Part.WALL));
				}
				// Along the walls, away from the stair and the four ways out.
				if (ring == GREAT_HALL - 1 && across > 1 && wear.chance(x, 1, z, 4) < 0.3) sink.set(x, 1, z, Part.RUBBLE);
			}
		}
	}

	/** Wear that never leaves a hole, because rock, or somebody's room, lies behind. */
	private static Part mark(Builder.Wear wear, int x, int y, int z, Part part) {
		Part worn = wear.apply(x, y, z, part);
		return worn != Part.AIR || part == Part.AIR ? worn : wear.fate() == SiteFate.Kind.RAVAGED ? Part.SCORCHED : Part.RUBBLE;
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
		descend(plan, way, section -> sink);
	}

	/** The same with a sink for each section, as in {@link #carve(TownPlan, int, Function)}. */
	public static void descend(TownPlan plan, DeepStair way, Function<Section, Sink> sinks) {
		boolean ruined = plan.fate().kind().ruined();
		// Built as if it left the halls to the south, and mirrored if it does not.
		Function<Section, Sink> facing = section -> {
			Sink sink = sinks.apply(section);
			return way.side() > 0 ? sink : (x, y, z, part) -> sink.set(x, y, -z, part.mirrored());
		};
		Sink out = facing.apply(Section.WAY_DOWN), cavern = facing.apply(Section.CAVERN);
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
		platform(way.drop(), (x, y, z, part) -> cavern.set(way.line() + 2 + x, y, end + 4 + z, part));
		shaft(way.drop(), ruined, (x, y, z, part) -> out.set(way.line() + 2 + x, y, end + 4 + z, part));
	}

	/** Level ground around the foot of the stair, with room to stand. */
	private static void platform(int drop, Sink sink) {
		int platform = DeepStair.PLATFORM;
		for (int x = -platform; x <= platform; x++) {
			for (int z = -platform; z <= platform; z++) {
				for (int y = 1; y <= DeepStair.UNEVEN; y++) sink.set(x, -drop - y, z, Part.FOUNDATION);
				sink.set(x, -drop, z, Part.FLOOR);
				for (int y = 1; y <= 3; y++) sink.set(x, y - drop, z, Part.AIR);
			}
		}
	}

	/** A stair with a gate at the top, at (-2, -3). Relative to the middle of the stair and the floor of the halls. */
	private static void shaft(int drop, boolean ruined, Sink sink) {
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
	private static void stair(int drop, boolean ruined, int hall, Sink sink) {
		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) {
				int ring = Math.max(Math.abs(x), Math.abs(z));
				if (ring == 3) {
					for (int y = hall; y < drop; y++) sink.set(x, y, z, Part.WALL);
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
