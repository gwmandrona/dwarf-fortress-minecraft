package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.building.Mass.Roof;
import io.github.gwmandrona.dfworlds.building.Rooms.Kept;
import io.github.gwmandrona.dfworlds.building.Rooms.Room;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayList;
import java.util.List;

/** What the large buildings of a town have in common: porches, buttresses, columns, high halls, and rows of rooms upstairs. */
class Landmark {
	static final int STOREY = Frame.STOREY;
	private static final Side[] ROUND = {Side.NORTH, Side.EAST, Side.SOUTH, Side.WEST};

	final Drawing d;
	final Look look;
	/** From the middle to the edge of the plot. */
	final int hx, hz;
	final int storeys;

	Landmark(Drawing d, Look look, int width, int depth, int storeys) {
		this.d = d;
		this.look = look;
		hx = width / 2;
		hz = depth / 2;
		this.storeys = storeys;
	}

	boolean isDry() { return look.culture() == Culture.HUMAN && look.region().isDry(); }

	/** Flat where nobody needs a slope. */
	Roof roof(Roof usual) { return isDry() ? Roof.FLAT : usual; }

	Stuff lamp() { return look.culture() == Culture.GOBLIN ? Stuff.SOUL_LANTERN : Stuff.LANTERN; }

	Stuff steps() { return look.culture() == Culture.DWARF || look.culture() == Culture.GOBLIN || isDry() ? Stuff.STONE : Stuff.PLANKS; }

	Frame raise(Frame.Style style, List<Mass> masses) {
		Frame frame = new Frame(d, look, style, hz, masses);
		frame.raise();
		return frame;
	}

	/** A door in a carved frame with lamps on both sides, which are on the wall so that nobody walks into them. */
	void door() {
		boolean goblin = look.culture() == Culture.GOBLIN;
		for (int side = -1; side <= 1; side += 2) {
			for (int y = 1; y <= 3; y++) d.set(side, y, hz, y == 3 ? Stuff.CARVED : Stuff.TRIM);
			if (d.isFree(side * 2, 3, hz + 1)) {
				d.set(side * 2, 3, hz + 1, Stuff.PLANKS, Shape.SLAB, Side.SOUTH);
				d.set(side * 2, 2, hz + 1, Brick.of(goblin ? Stuff.SOUL_LANTERN : Stuff.LANTERN, Side.UP));
			}
		}
		d.set(0, 0, hz, Stuff.BASE);
		d.set(0, 1, hz, Stuff.PLANKS, Shape.DOOR, Side.SOUTH);
		d.set(0, 2, hz, Stuff.AIR);
		d.set(0, 3, hz, Stuff.CARVED);
	}

	/** Leans on a wall, from its foot to this height. */
	void buttress(int x, int z, Side out, int height) {
		for (int y = -1; y < height; y++) d.set(x, y, z, y == 1 ? Stuff.TRIM : y < 1 ? Stuff.BASE : Stuff.STONE);
		d.set(x, height, z, look.culture() == Culture.ELF ? Stuff.PLANKS : Stuff.TRIM, Shape.STAIR, out.opposite());
	}

	/** One on both long sides at each of these places. The one in the middle of the east side carries the engraving. */
	void buttresses(int x, int height, int... at) {
		for (int z : at) {
			buttress(x, z, Side.EAST, height);
			buttress(-x, z, Side.WEST, height);
		}
	}

	/** A pillar with a foot and a head. */
	void column(int x, int z, int floor, int height) {
		for (int y = floor + 1; y < floor + height; y++) d.set(x, y, z, y == floor + 1 || y == floor + height - 1 ? Stuff.CARVED : Stuff.TRIM);
		for (Side side : ROUND) {
			int nx = x + side.dx(), nz = z + side.dz(), y = floor + height - 1;
			if (d.isFree(nx, y, nz) && height > 3) d.set(nx, y, nz, Stuff.TRIM, Shape.ARCH, side.opposite());
		}
	}

	/** Takes out the floor of an upper storey, so that the hall below is as high as both. */
	void open(int storey, int x0, int z0, int x1, int z1) {
		for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) if (d.get(x, storey * STOREY, z) != null && d.get(x, storey * STOREY, z).stuff() == Stuff.FLOOR) d.set(x, storey * STOREY, z, Stuff.AIR);
	}

	/** The same, with a rail around the hole. */
	void gallery(int storey, int x0, int z0, int x1, int z1) {
		open(storey, x0, z0, x1, z1);
		int y = storey * STOREY + 1;
		for (int x = x0 - 1; x <= x1 + 1; x++) {
			for (int z = z0 - 1; z <= z1 + 1; z++) {
				boolean rim = x < x0 || x > x1 || z < z0 || z > z1;
				if (rim && d.isFree(x, y, z) && d.isSolid(x, y - 1, z)) d.set(x, y, z, steps() == Stuff.STONE ? Brick.of(Stuff.TRIM, Shape.WALL) : Brick.of(Stuff.PLANKS, Shape.FENCE));
			}
		}
	}

	/** Cloth on a wall, which hangs into the room. */
	void banner(int x, int y, int z, Side in) {
		if (d.isFree(x, y, z) && d.isFree(x, y - 1, z) && d.isSolid(x - in.dx(), y, z - in.dz())) d.set(x, y, z, Brick.of(Stuff.BANNER, in));
	}

	/** Lamps on a ring of iron, far below a high ceiling. */
	void chandelier(int x, int y, int z) {
		if (!d.isFree(x, y, z)) return;
		d.hang(x, y, z, lamp());
		if (d.isFree(x, y + 1, z) || d.stuff(x, y + 1, z) != Stuff.CHAIN) return;
		for (Side side : ROUND) {
			int nx = x + side.dx(), nz = z + side.dz();
			if (!d.isFree(nx, y + 1, nz) || !d.isFree(nx, y, nz)) continue;
			d.set(nx, y + 1, nz, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
			d.set(nx, y, nz, Brick.of(lamp(), Side.UP));
		}
		d.set(x, y + 1, z, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
	}

	/**
	 * A passage along the north side of an upper floor, with a row of rooms behind it.
	 *
	 * @param rooms what each of them holds, by turns
	 */
	void chambers(int y, int x0, int z0, int x1, int z1, List<List<Rooms.Piece>> rooms) {
		int wall = z0 + 2, count = Math.max(1, (x1 - x0 + 2) / 6);
		for (int x = x0; x <= x1; x++) {
			partition(x, y, wall);
			// A rail would close the narrow way to the doors.
			Brick rail = d.get(x, y + 1, wall - 1);
			if (rail != null && (rail.shape() == Shape.FENCE || rail.shape() == Shape.WALL)) d.set(x, y + 1, wall - 1, Stuff.AIR);
		}
		int from = x0;
		for (int i = 0; i < count; i++) {
			int to = i == count - 1 ? x1 : x0 + (x1 - x0 + 2) * (i + 1) / count - 2, door = (from + to) / 2;
			if (i < count - 1) for (int z = wall + 1; z <= z1; z++) partition(to + 1, y, z);
			if (d.isSolid(door, y, wall) && d.stuff(door, y + 1, wall) == Stuff.PLANKS) {
				d.set(door, y + 1, wall, Stuff.PLANKS, Shape.DOOR, Side.SOUTH);
				d.set(door, y + 2, wall, Stuff.AIR);
			}
			Room room = new Room(from, wall + 1, to, z1, y);
			Rooms.line(d, room, rooms.get(i % rooms.size()), room.width() + 1, 2, (x, z) -> z == wall + 1 && Math.abs(x - door) <= 1);
			Rooms.light(d, room, 3, lamp());
			from = to + 2;
		}
		Rooms.light(d, new Room(x0, z0, x1, wall - 1, y), 3, lamp());
	}

	/** A thin wall, only where there is a floor to stand on. */
	void partition(int x, int y, int z) {
		if (!d.isSolid(x, y, z) || !d.isFree(x, y + 1, z)) return;
		for (int up = 1; up <= 3; up++) d.set(x, y + up, z, up == 2 ? Stuff.PLASTER : Stuff.PLANKS);
	}

	/** Steps along the north wall to every floor, and a rail beside them. */
	void stairs(int x, int z, int floors) {
		for (int storey = 1; storey < floors; storey++) {
			Rooms.flight(d, x, (storey - 1) * STOREY, z, Side.WEST, STOREY, steps());
			for (int at = x - 2; at <= x; at++) if (d.isFree(at, storey * STOREY + 1, z + 1)) d.set(at, storey * STOREY + 1, z + 1, steps() == Stuff.STONE ? Brick.of(Stuff.TRIM, Shape.WALL) : Brick.of(Stuff.PLANKS, Shape.FENCE));
		}
	}

	static Kept clear(int stairsX, int stairsZ) { return (x, z) -> Math.abs(x) <= 1 && z >= -1 || z >= stairsZ && z <= stairsZ + 1 && x >= stairsX - 4 && x <= stairsX; }

	/** What tells from afar who built it. */
	void ornaments() {
		if (look.culture() == Culture.ELF) ElfHouse.overgrow(d, look, 3);
		if (look.culture() != Culture.GOBLIN) return;
		// Spikes along every ridge and at the edges of the roof.
		List<int[]> tops = new ArrayList<>();
		d.each((x, y, z, brick) -> {
			boolean high = brick.stuff() == Stuff.RIDGE && brick.shape() == Shape.SLAB && (x + z) % 3 == 0;
			if (high && d.isFree(x, y + 1, z)) tops.add(new int[] {x, y, z});
		});
		for (int[] at : tops) {
			d.set(at[0], at[1], at[2], Stuff.RIDGE);
			GoblinHouse.spike(d, at[0], at[1] + 1, at[2], 1 + look.pick(at[0] * 5 + at[2], 3));
		}
	}
}
