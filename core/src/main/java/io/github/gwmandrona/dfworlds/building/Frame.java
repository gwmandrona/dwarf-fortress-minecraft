package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.building.Mass.Roof;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayList;
import java.util.List;

/** Raises the walls, floors and roof of a house from its {@link Mass}es, with posts, windows, eaves and gables. */
final class Frame {
	static final int STOREY = 4;
	private static final Side[] WALLS = {Side.NORTH, Side.EAST, Side.SOUTH, Side.WEST};

	/**
	 * What a people makes the parts of a house of.
	 *
	 * @param foot     the lowest row of the walls
	 * @param ground   walls of the ground floor
	 * @param upper    walls of the floors above, and gables
	 * @param post     upright beams, which stand at every corner
	 * @param beam     level beams between the floors
	 * @param shutters beside the windows
	 * @param tall     windows two blocks high
	 * @param merlons  flat roofs have teeth to hide behind
	 */
	record Style(Stuff foot, Stuff ground, Stuff upper, Stuff post, Stuff beam, Stuff window, boolean shutters, boolean tall, int eaves, boolean merlons) {}

	/** How a people builds its larger houses. */
	static Style publicStyle(Look look) {
		return switch (look.culture()) {
			case HUMAN -> look.region().isDry() ? new Style(Stuff.STONE, Stuff.PLASTER, Stuff.PLASTER, Stuff.TRIM, Stuff.STONE, Stuff.GLASS, true, true, 0, true)
				: new Style(Stuff.BASE, Stuff.STONE, look.wealth() > 1 && look.pick(12, 2) == 0 ? Stuff.STONE : Stuff.PLASTER, Stuff.BEAM, Stuff.TIMBER, Stuff.GLASS, true, true, 1, true);
			case DWARF -> new Style(Stuff.BASE, Stuff.STONE, Stuff.STONE, Stuff.TRIM, Stuff.TRIM, Stuff.GLASS, false, false, 1, true);
			case ELF -> new Style(Stuff.STONE, Stuff.PLASTER, Stuff.PLASTER, Stuff.BEAM, Stuff.TIMBER, Stuff.GLASS, false, true, 1, false);
			case GOBLIN -> new Style(Stuff.BASE, Stuff.PLASTER, Stuff.PLASTER, Stuff.TRIM, Stuff.RIDGE, Stuff.BARS, false, false, 1, true);
		};
	}

	/** Bare stone all the way up. */
	static Style stoneStyle(Look look) {
		Style usual = publicStyle(look);
		boolean stony = look.culture() == Culture.HUMAN && !look.region().isDry();
		return new Style(Stuff.BASE, look.culture() == Culture.GOBLIN ? Stuff.PLASTER : Stuff.STONE, look.culture() == Culture.GOBLIN ? Stuff.PLASTER : Stuff.STONE, stony ? Stuff.TRIM : usual.post(),
			stony ? Stuff.TRIM : usual.beam(), usual.window(), false, true, usual.eaves(), true);
	}

	private final Drawing d;
	private final Look look;
	private final Style style;
	private final List<Mass> masses;
	private final int doorZ;

	Frame(Drawing d, Look look, Style style, int doorZ, List<Mass> masses) {
		this.d = d;
		this.look = look;
		this.style = style;
		this.masses = masses;
		this.doorZ = doorZ;
	}

	boolean covers(int storey, int x, int z) { return masses.stream().anyMatch(m -> m.covers(storey, x, z)); }

	/** True for the outer ring of a floor. Corners count, so that nothing leaks out diagonally. */
	boolean isWall(int storey, int x, int z) {
		if (!covers(storey, x, z)) return false;
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (!covers(storey, x + dx, z + dz)) return true;
		return false;
	}

	private int west() { return masses.stream().mapToInt(Mass::x0).min().orElseThrow() - style.eaves(); }
	private int east() { return masses.stream().mapToInt(Mass::x1).max().orElseThrow() + style.eaves(); }
	private int north() { return masses.stream().mapToInt(Mass::z0).min().orElseThrow() - style.eaves(); }
	private int south() { return masses.stream().mapToInt(m -> m.south(m.storeys() - 1)).max().orElseThrow() + style.eaves(); }
	private int storeys() { return masses.stream().mapToInt(Mass::storeys).max().orElseThrow(); }

	void raise() {
		for (int storey = 0; storey < storeys(); storey++) {
			for (int x = west(); x <= east(); x++) for (int z = north(); z <= south(); z++) if (covers(storey, x, z)) column(storey, x, z);
		}
		for (int storey = 0; storey < storeys(); storey++) for (Side side : WALLS) runs(storey, side);
		roof();
	}

	private static Brick post(Stuff stuff) { return Brick.of(stuff, Side.UP); }

	private void column(int storey, int x, int z) {
		int y = storey * STOREY;
		boolean wall = isWall(storey, x, z);
		if (storey == 0) d.set(x, -1, z, Stuff.BASE);
		d.set(x, y, z, wall ? storey == 0 ? Brick.of(Stuff.BASE) : beam(storey, x, z) : Brick.of(Stuff.FLOOR));
		for (int up = 1; up < STOREY; up++) {
			d.set(x, y + up, z, !wall ? Stuff.AIR : storey > 0 ? style.upper() : up == 1 ? style.foot() : style.ground());
		}
		if (!covers(storey + 1, x, z)) d.set(x, y + STOREY, z, wall ? beam(storey, x, z) : Brick.of(Stuff.FLOOR));
	}

	/** Lies along the wall. */
	private Brick beam(int storey, int x, int z) {
		boolean alongX = covers(storey, x - 1, z) && covers(storey, x + 1, z) && !(covers(storey, x, z - 1) && covers(storey, x, z + 1) && isWall(storey, x, z - 1) && isWall(storey, x, z + 1));
		return Brick.of(style.beam(), alongX ? Side.EAST : Side.SOUTH);
	}

	// --- Walls -------------------------------------------------------------------------------------------------------

	/** Finds each straight stretch of wall that faces this way. */
	private void runs(int storey, Side out) {
		boolean alongX = out.dx() == 0;
		for (int line = alongX ? north() : west(); line <= (alongX ? south() : east()); line++) {
			int start = Integer.MIN_VALUE;
			for (int at = alongX ? west() : north(); at <= (alongX ? east() : south()) + 1; at++) {
				int x = alongX ? at : line, z = alongX ? line : at;
				boolean here = covers(storey, x, z) && !covers(storey, x + out.dx(), z + out.dz());
				if (here && start == Integer.MIN_VALUE) start = at;
				if (!here && start != Integer.MIN_VALUE) {
					run(storey, out, line, start, at - 1);
					start = Integer.MIN_VALUE;
				}
			}
		}
	}

	private void run(int storey, Side out, int line, int from, int to) {
		boolean door = storey == 0 && out == Side.SOUTH && line == doorZ && from <= 0 && to >= 0;
		List<Integer> posts = new ArrayList<>();
		if (door) {
			split(posts, from, -1);
			split(posts, 1, to);
		} else {
			split(posts, from, to);
		}
		for (int post : posts) {
			for (int up = 1; up < STOREY; up++) put(out, line, post, storey * STOREY + up, 0, post(style.post()));
		}
		for (int i = 0; i + 1 < posts.size(); i++) {
			if (!(door && posts.get(i) == -1)) window(storey, out, line, posts.get(i), posts.get(i + 1));
		}
	}

	/** A post at both ends, and more so that none are further apart than five blocks. */
	private static void split(List<Integer> posts, int from, int to) {
		int length = to - from, parts = Math.max(1, Math.round(length / 4f));
		for (int i = 0; i <= parts; i++) posts.add(from + Math.round((float) length * i / parts));
	}

	private void put(Side out, int line, int at, int y, int away, Brick brick) {
		int l = line + away * (out.dx() + out.dz());
		if (out.dx() == 0) d.set(at, y, l, brick);
		else d.set(l, y, at, brick);
	}

	private boolean isOpen(Side out, int line, int at, int y, int away) {
		int l = line + away * (out.dx() + out.dz());
		return out.dx() == 0 ? d.isFree(at, y, l) : d.isFree(l, y, at);
	}

	private void window(int storey, Side out, int line, int from, int to) {
		int inside = to - from - 1, y = storey * STOREY;
		if (inside < 1 || style.window() == Stuff.AIR) return;
		int width = inside >= 5 ? 3 : inside == 3 ? 1 : Math.min(inside, 2), first = from + 1 + (inside - width) / 2, last = first + width - 1;
		boolean tall = style.tall() && (storey > 0 || look.pick(11, 2) == 0);
		for (int at = first; at <= last; at++) {
			for (int up = 2; up <= (tall ? 3 : 2); up++) put(out, line, at, y + up, 0, Brick.of(style.window()));
		}
		if (style.shutters() && inside - width >= 2) {
			for (int at : new int[] {first - 1, last + 1}) {
				for (int up = 2; up <= (tall ? 3 : 2); up++) {
					if (isOpen(out, line, at, y + up, 1)) put(out, line, at, y + up, 1, Brick.of(Stuff.PLANKS, Shape.SHUTTER, out.opposite()));
				}
			}
		}
		// A box of flowers under some of them.
		if (style.shutters() && look.pick(line * 31 + from * 7 + storey, 3) == 0) {
			for (int at = first; at <= last; at++) {
				if (!isOpen(out, line, at, y + 1, 1) || !isOpen(out, line, at, y + 2, 1)) continue;
				put(out, line, at, y + 1, 1, Brick.of(Stuff.PLANKS, Shape.LID, out.opposite()));
				put(out, line, at, y + 2, 1, Brick.of(Stuff.PLANT));
			}
		}
	}

	// --- Roofs -------------------------------------------------------------------------------------------------------

	private Mass highest(int x, int z) {
		Mass best = null;
		int top = -1;
		for (Mass mass : masses) {
			int height = mass.roofAt(x, z, style.eaves());
			if (height > top) {
				top = height;
				best = mass;
			}
		}
		return best;
	}

	private void roof() {
		for (int x = west(); x <= east(); x++) {
			for (int z = north(); z <= south(); z++) {
				Mass mass = highest(x, z);
				if (mass == null) continue;
				if (mass.roof() == Roof.FLAT) {
					flat(mass, x, z);
					continue;
				}
				int y = mass.roofAt(x, z, style.eaves()), storey = Math.floorDiv(y, STOREY);
				// A higher part of the house stands here.
				if (covers(storey, x, z) && y < mass.top() || covers(mass.storeys(), x, z)) continue;
				boolean within = mass.covers(mass.storeys() - 1, x, z);
				if (within) attic(mass, x, z, y);
				slope(mass, x, z, y);
			}
		}
	}

	private void slope(Mass mass, int x, int z, int y) {
		int e = style.eaves(), south = mass.south(mass.storeys() - 1);
		int w = x - mass.x0(), o = mass.x1() - x, n = z - mass.z0(), s = south - z;
		boolean acrossX = mass.roof() == Roof.ALONG_Z || mass.roof() == Roof.HIP && Math.min(w, o) <= Math.min(n, s);
		int low = acrossX ? w : n, high = acrossX ? o : s;
		boolean verge = mass.roof() == Roof.ALONG_X ? w == -e || o == -e : mass.roof() == Roof.ALONG_Z && (n == -e || s == -e);
		Stuff stuff = verge ? Stuff.RIDGE : Stuff.ROOF;
		if (low == high) {
			d.set(x, y, z, Brick.of(Stuff.RIDGE, Shape.SLAB));
			if (verge) d.set(x, y - 1, z, Brick.of(Stuff.RIDGE));
			return;
		}
		Side up = acrossX ? low < high ? Side.EAST : Side.WEST : low < high ? Side.SOUTH : Side.NORTH;
		d.set(x, y, z, stuff, Shape.STAIR, up);
		// The edge is as thick as a real roof.
		if (verge && Math.min(low, high) > -e) d.add(x, y - 1, z, Brick.of(stuff, Shape.ARCH, up.opposite()));
	}

	/** The room under the roof, and the gables at its ends. */
	private void attic(Mass mass, int x, int z, int y) {
		int south = mass.south(mass.storeys() - 1), middle = mass.roof() == Roof.ALONG_X ? (mass.z0() + south) / 2 : (mass.x0() + mass.x1()) / 2;
		boolean gable = mass.roof() == Roof.ALONG_X ? x == mass.x0() || x == mass.x1() : mass.roof() == Roof.ALONG_Z && (z == mass.z0() || z == south);
		int along = mass.roof() == Roof.ALONG_X ? z : x, half = mass.roof() == Roof.ALONG_X ? (south - mass.z0()) / 2 : (mass.x1() - mass.x0()) / 2;
		for (int up = mass.top() + 1; up < y; up++) {
			// Two houses that run into each other share the space.
			int at = up;
			boolean inner = masses.stream().anyMatch(m -> !m.equals(mass) && isWithin(m, x, z) && (at < m.top() || at < m.roofAt(x, z, style.eaves())));
			if (!gable || inner) {
				d.set(x, up, z, Stuff.AIR);
				continue;
			}
			int level = up - mass.top();
			boolean window = half >= 4 && along == middle && (level == 2 || level == 3 && half >= 5) && style.window() != Stuff.AIR;
			boolean post = half >= 4 && Math.abs(along - middle) == (half >= 6 ? 3 : 2);
			d.set(x, up, z, window ? Brick.of(style.window()) : post ? post(style.post()) : Brick.of(style.upper()));
		}
	}

	private static boolean isWithin(Mass m, int x, int z) { return x > m.x0() && x < m.x1() && z > m.z0() && z < m.south(m.storeys() - 1); }

	/** A roof to sit on, with a low wall around it. */
	private void flat(Mass mass, int x, int z) {
		if (!mass.covers(mass.storeys() - 1, x, z) || covers(mass.storeys(), x, z)) return;
		int top = mass.top();
		boolean edge = isWall(mass.storeys() - 1, x, z);
		d.set(x, top, z, edge ? style.beam() == Stuff.BEAM ? Stuff.TRIM : style.beam() : Stuff.ROOF);
		if (edge) {
			boolean corner = (x == mass.x0() || x == mass.x1()) && (z == mass.z0() || z == mass.south(mass.storeys() - 1));
			d.set(x, top + 1, z, corner ? Brick.of(Stuff.TRIM) : Brick.of(style.upper()));
			if (corner) d.set(x, top + 2, z, Brick.of(Stuff.TRIM, Shape.SLAB));
			else if (style.merlons() && (x + z & 1) == 0) d.set(x, top + 2, z, Brick.of(style.upper()));
		}
	}
}
