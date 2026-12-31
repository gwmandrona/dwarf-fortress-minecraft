package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Stuff;
import io.github.gwmandrona.dfworlds.story.TownPlan.*;
import java.util.*;

/**
 * Raises one plot block by block, then lets its fate wear it down. It speaks in parts such as WALL and
 * ROOF, not Minecraft blocks, so each people can have its own materials and this can be tested alone.
 */
public final class Builder {
	public enum Part { AIR, LADDER, FOUNDATION, FLOOR, WALL, CORNER, WINDOW, ROOF, DOOR, LIGHT, BED, TABLE, SHELF, ALTAR, GRAVE,
		BARREL, ENGRAVING, RUBBLE, SCORCHED, OVERGROWN, LAMP, CLOTH, CAMPFIRE, CANDLE,
		/** Holds books that can be taken out, like barrels hold goods. */
		BOOKCASE,
		/** With an open book on it, for a reader who stands on the named side. */
		LECTERN_NORTH, LECTERN_SOUTH,
		/** Opens for a button and not for a hand. Like DOOR, this is the lower half. */
		IRON_DOOR,
		/** On the named side of a wall. */
		BUTTON_NORTH, BUTTON_SOUTH,
		/** A stair block that rises towards the named side. */
		STEP_NORTH, STEP_EAST, STEP_SOUTH, STEP_WEST;

		/** The same part with north and south swapped. */
		Part mirrored() {
			return switch (this) {
				case STEP_NORTH -> STEP_SOUTH;
				case STEP_SOUTH -> STEP_NORTH;
				case LECTERN_NORTH -> LECTERN_SOUTH;
				case LECTERN_SOUTH -> LECTERN_NORTH;
				case BUTTON_NORTH -> BUTTON_SOUTH;
				case BUTTON_SOUTH -> BUTTON_NORTH;
				default -> this;
			};
		}
	}

	@FunctionalInterface
	public interface Sink {
		/**
		 * Coordinates are relative to the plot's centre; y 0 is the floor.
		 * A later call for the same place replaces an earlier one. DOOR is the lower half, and BED is the foot,
		 * with the head one block north.
		 */
		void set(int x, int y, int z, Part part);
	}

	public static final int STOREY = 4;

	private Builder() {}

	public static void build(Plot plot, SiteFate.Kind fate, long seed, Sink sink) {
		if (plot.use() == Use.DEN) {
			den(plot.width() / 2, sink);
			return;
		}
		if (plot.use() == Use.TENT || plot.use() == Use.FIRE) {
			camp(plot, sink);
			return;
		}
		int hx = plot.width() / 2, hz = plot.depth() / 2, top = plot.storeys() * STOREY;
		Wear wear = new Wear(fate, seed, top);
		for (int x = -hx; x <= hx; x++) {
			for (int z = -hz; z <= hz; z++) {
				boolean edgeX = Math.abs(x) == hx, edgeZ = Math.abs(z) == hz;
				boolean corner = edgeX && edgeZ, edge = edgeX || edgeZ;
				sink.set(x, -1, z, Part.FOUNDATION);
				for (int y = 0; y <= top; y++) {
					int level = y % STOREY;
					Part part;
					if (y == top) part = Part.ROOF;
					else if (corner) part = Part.CORNER;
					else if (level == 0) part = Part.FLOOR;
					else if (edge) part = level == 2 && (x + z) % 3 == 0 ? Part.WINDOW : Part.WALL;
					else part = Part.AIR;
					sink.set(x, y, z, wear.apply(x, y, z, part));
				}
			}
		}
		if (pitched(plot)) {
			for (int step = 1; step <= roofHeight(plot); step++) {
				for (int x = -hx + step; x <= hx - step; x++) {
					for (int z = -hz + step; z <= hz - step; z++) {
						// Each layer is a ring one block further in, and the last one closes the ridge.
						boolean rim = Math.abs(x) == hx - step || Math.abs(z) == hz - step;
						if (rim) sink.set(x, top + step, z, wear.apply(x, top + step, z, Part.ROOF));
					}
				}
			}
		}
		// The door is in the middle of the south wall. In a ruin it is a gap, so there is always a way in.
		boolean open = fate.ruined() || wear.isDoorBroken();
		sink.set(0, 1, hz, open ? Part.AIR : Part.DOOR);
		if (open) sink.set(0, 2, hz, Part.AIR);
		if (!fate.ruined()) for (int floor = 1; floor < plot.storeys(); floor++) ladder(hx, hz, floor * STOREY, sink);
		furnish(plot, hx, hz, 3, fate, sink);
	}

	private static boolean pitched(Plot plot) {
		return plot.use() == Use.HOME || plot.use() == Use.TAVERN;
	}

	/** Blocks the roof rises above the top of the walls. */
	public static int roofHeight(Plot plot) {
		if (plot.look() != null) return Math.max(0, Drawings.whole(plot).top() - plot.height());
		return pitched(plot) ? Math.min(plot.width(), plot.depth()) / 2 : 0;
	}

	/** A broken ring of stones that marks a lair, open to the south. */
	private static void den(int radius, Sink sink) {
		for (int x = -radius; x <= radius; x++) {
			for (int z = -radius; z <= radius; z++) {
				long distance = Math.round(Math.sqrt(x * x + z * z));
				if (distance != radius || Math.abs(x) < 2 && z > 0) continue;
				for (int y = 0; y <= Math.floorMod(x * 7 + z * 3, 4); y++) sink.set(x, y, z, Part.RUBBLE);
			}
		}
	}

	/** A fire, or a tent open at both ends. */
	private static void camp(Plot plot, Sink sink) {
		int hx = plot.width() / 2, hz = plot.depth() / 2;
		for (int x = -hx; x <= hx; x++) {
			for (int z = -hz; z <= hz; z++) {
				sink.set(x, 0, z, Part.FOUNDATION);
				for (int y = 1; y <= 3; y++) {
					// The cloth leans in from both sides and meets above the middle.
					sink.set(x, y, z, plot.use() == Use.TENT && Math.abs(x) + y == 3 ? Part.CLOTH : Part.AIR);
				}
			}
		}
		if (plot.use() == Use.FIRE) sink.set(0, 1, 0, Part.CAMPFIRE);
	}

	/** Where the barrels of a tavern or market stand, and the chest of a guild. Other buildings have none. */
	public static List<int[]> barrels(Plot plot) {
		if (plot.use() == Use.GUILD) return List.of(new int[] {0, 1, -plot.depth() / 2 + 2});
		if (plot.use() != Use.TAVERN && plot.use() != Use.MARKET) return List.of();
		if (plot.look() != null) return Drawings.find(plot, Stuff.BARREL);
		List<int[]> places = new ArrayList<>();
		for (int z = -plot.depth() / 2 + 2; z < plot.depth() / 2 - 1; z += 2) places.add(new int[] {-plot.width() / 2 + 1, 1, z});
		return places;
	}

	/** Where the bookcases of a library stand. Other buildings have none. They face east. */
	public static List<int[]> bookcases(Plot plot) {
		if (plot.use() != Use.LIBRARY) return List.of();
		if (plot.look() != null) return Drawings.find(plot, Stuff.BOOKCASE);
		List<int[]> places = new ArrayList<>();
		for (int z = -plot.depth() / 2 + 2; z < plot.depth() / 2 - 1; z += 2) places.add(new int[] {-plot.width() / 2 + 1, 2, z});
		return places;
	}

	/** Where the lectern of a hall or tower stands, if the plot is one and no ruin. */
	public static Optional<int[]> lectern(Plot plot) {
		return plot.use() == Use.HALL || plot.use() == Use.TOWER ? Optional.of(new int[] {0, 1, -plot.depth() / 2 + 2}) : Optional.empty();
	}

	/** Where the altar of a temple stands, unless it is a ruin. */
	public static int[] altar(Plot plot) {
		return new int[] {0, 1, -plot.depth() / 2 + 2};
	}

	/** A ladder up the back corner, through the floor above. */
	private static void ladder(int hx, int hz, int y, Sink sink) {
		for (int rung = y - STOREY + 1; rung <= y; rung++) sink.set(-hx + 1, rung, -hz + 1, Part.LADDER);
	}

	static void furnish(Plot plot, int hx, int hz, int lightY, SiteFate.Kind fate, Sink sink) {
		sink.set(hx, 2, 0, Part.ENGRAVING);
		if (fate.ruined()) return;
		sink.set(0, lightY, 0, Part.LIGHT);
		switch (plot.use()) {
			case HOME -> { sink.set(hx - 1, 1, -hz + 2, Part.BED); sink.set(-hx + 1, 1, hz - 1, Part.TABLE); }
			case TEMPLE -> {
				int[] altar = altar(plot);
				sink.set(altar[0], altar[1], altar[2], Part.ALTAR);
				for (int side = -1; side <= 1; side += 2) {
					sink.set(side, 1, altar[2], Part.CANDLE);
					// Benches that face the altar, with a way between them.
					for (int z = 1; z < hz - 1; z += 2) for (int x = 2; x < hx - 1; x++) sink.set(side * x, 1, z, Part.STEP_SOUTH);
				}
			}
			case LIBRARY -> {
				for (int[] at : bookcases(plot)) {
					sink.set(at[0], at[1] - 1, at[2], Part.SHELF);
					sink.set(at[0], at[1], at[2], Part.BOOKCASE);
				}
			}
			case HALL, TOWER -> lectern(plot).ifPresent(at -> sink.set(at[0], at[1], at[2], Part.LECTERN_SOUTH));
			case TAVERN, MARKET -> { for (int[] at : barrels(plot)) sink.set(at[0], at[1], at[2], Part.BARREL); sink.set(2, 1, 0, Part.TABLE); }
			case TOMB -> { for (int z = -hz + 2; z < hz - 1; z += 2) sink.set(-hx + 2, 1, z, Part.GRAVE); }
			default -> sink.set(0, 1, -hz + 2, Part.TABLE);
		}
	}

	/** Each fate leaves its own marks, so a player can tell what happened by looking. */
	record Wear(SiteFate.Kind fate, long seed, int top) {
		Part apply(int x, int y, int z, Part part) {
			if (fate == SiteFate.Kind.PLUNDERED) return isRobbed() ? rob(x, y, z, part) : part;
			if (!fate.ruined() || part == Part.AIR || (y == 0 && part == Part.FLOOR && chance(x, y, z, 1) > 0.2)) return part;
			double roll = chance(x, y, z, 2);
			double height = (double) y / top;
			return switch (fate) {
				// Fire and claws: no roof, blackened stumps.
				case RAVAGED -> part == Part.ROOF || roll < height * 1.1 ? Part.AIR : roll < 0.75 ? Part.SCORCHED : part;
				// Siege: one side breached, the rest mostly standing.
				case SACKED -> chance(x / 3, 0, z / 3, 3) < 0.3 && y > 0 ? (y == 1 ? Part.RUBBLE : Part.AIR)
						: roll < height * 0.35 ? Part.AIR : part;
				// Time: whole walls, sagging roof, plants everywhere.
				default -> part == Part.ROOF && roll < 0.35 || part == Part.WINDOW ? Part.AIR : roll < 0.5 ? Part.OVERGROWN : part;
			};
		}

		/** Robbers do not get to every building. */
		private boolean isRobbed() { return chance(0, 0, 0, 5) < 0.6; }

		boolean isDoorBroken() { return fate == SiteFate.Kind.PLUNDERED && isRobbed() && chance(0, 1, 0, 6) < 0.6; }

		/** Broken windows, scorched walls and holes in the roof, but still a house to live in. */
		private Part rob(int x, int y, int z, Part part) {
			return switch (part) {
				case WINDOW -> chance(x, y, z, 7) < 0.75 ? Part.AIR : part;
				// The lamp hangs from the middle.
				case ROOF -> (x != 0 || z != 0) && chance(Math.floorDiv(x, 2), 0, Math.floorDiv(z, 2), 8) < 0.15 ? Part.AIR : part;
				case WALL, CORNER -> chance(Math.floorDiv(x, 3), y / STOREY, Math.floorDiv(z, 3), 9) < 0.35 && chance(x, y, z, 10) < 0.7 ? Part.SCORCHED : part;
				default -> part;
			};
		}

		double chance(int x, int y, int z, int salt) {
			long h = seed ^ (x * 73428767L) ^ (y * 912931L << 7) ^ (z * 42317861L << 3) ^ (salt * 0x9E3779B97F4A7C15L);
			h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
			h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
			return ((h ^ (h >>> 31)) >>> 11) * 0x1.0p-53;
		}
	}
}
