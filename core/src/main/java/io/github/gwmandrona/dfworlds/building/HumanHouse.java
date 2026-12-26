package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.building.Mass.Roof;
import io.github.gwmandrona.dfworlds.building.Rooms.Room;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.List;

/** Homes of humans: timber frames on a stone foot under steep roofs, or mud and sandstone with flat roofs where it is dry. */
final class HumanHouse {
	private HumanHouse() {}

	static Frame.Style style(Look look) {
		if (look.region().isDry()) return new Frame.Style(Stuff.STONE, Stuff.PLASTER, Stuff.PLASTER, look.wealth() > 0 ? Stuff.TRIM : Stuff.PLASTER, Stuff.STONE, Stuff.GLASS, true, false, 0, false);
		boolean stone = look.wealth() > 0 && look.pick(1, 3) > 0;
		return new Frame.Style(stone ? Stuff.BASE : look.wealth() == 0 ? Stuff.PLANKS : Stuff.BASE, stone ? Stuff.STONE : Stuff.PLASTER, Stuff.PLASTER, Stuff.BEAM, look.pick(2, 2) == 0 ? Stuff.TIMBER : Stuff.BEAM,
			Stuff.GLASS, true, look.pick(3, 2) == 0, 1, false);
	}

	static void draw(Drawing d, Look look, int width, int depth, int storeys) {
		int hx = width / 2, hz = depth / 2;
		boolean dry = look.region().isDry();
		int plan = width >= 9 && depth >= 11 ? look.pick(4, 3) : 0;
		Roof across = dry ? Roof.FLAT : Roof.ALONG_X, along = dry ? Roof.FLAT : Roof.ALONG_Z;
		int jut = !dry && storeys > 1 && look.pick(5, 3) > 0 ? 1 : 0;
		List<Mass> masses = switch (plan) {
			// A wing with the door in it, and the main house across behind it.
			case 1 -> List.of(new Mass(-hx, -hz, hx, hz - 4, storeys, across), new Mass(-2, -hz + 2, hx, hz, Math.max(1, storeys - (dry ? 1 : 0)), along, jut));
			case 2 -> List.of(new Mass(-hx, -hz, hx, hz - 4, storeys, across), new Mass(-hx, -hz + 2, 2, hz, Math.max(1, storeys - 1), along));
			default -> List.of(new Mass(-hx, -hz, hx, hz, storeys, dry ? Roof.FLAT : width > depth || look.pick(6, 2) == 0 && depth - width < 4 ? Roof.ALONG_X : Roof.ALONG_Z, jut));
		};
		Frame frame = new Frame(d, look, style(look), hz, masses);
		frame.raise();
		door(d, look, hz);
		if (plan == 0 && !dry) hood(d, hz);
		int back = plan == 0 ? hz : hz - 4;
		if (plan != 0) porch(d, look, plan == 1 ? -hx : 3, plan == 1 ? -3 : hx, hz, back);
		if (!dry) chimney(d, look, plan == 2 ? hx + 1 : -hx - 1, -hz + 3, plan == 2 ? Side.WEST : Side.EAST);
		inside(d, look, frame, hx, hz, back, plan, storeys);
	}

	/** The door in its frame, with a small roof and a lamp. */
	static void door(Drawing d, Look look, int hz) {
		d.set(0, 0, hz, Stuff.BASE);
		d.set(0, 1, hz, Stuff.PLANKS, Shape.DOOR, Side.SOUTH);
		d.set(0, 2, hz, Stuff.AIR);
		d.set(0, 3, hz, look.region().isDry() ? Brick.of(Stuff.CARVED) : Brick.of(Stuff.TIMBER, Side.EAST));
	}

	/** A small roof over the door, if no upper floor is there. */
	private static void hood(Drawing d, int hz) {
		if (d.isFree(0, 4, hz + 1)) for (int x = -1; x <= 1; x++) d.add(x, 4, hz + 1, Brick.of(Stuff.RIDGE, Shape.STAIR, Side.NORTH));
	}

	/** Covered ground beside a wing, with a bench under it. */
	private static void porch(Drawing d, Look look, int x0, int x1, int hz, int back) {
		boolean garden = look.pick(7, 2) == 0;
		for (int x = x0; x <= x1; x++) {
			for (int z = back + 1; z <= hz; z++) {
				d.set(x, -1, z, Stuff.BASE);
				d.set(x, 0, z, garden ? Brick.of(Stuff.TURF) : Brick.of(Stuff.FLOOR));
				for (int y = 1; y <= 3; y++) d.add(x, y, z, Brick.AIR);
				boolean edge = z == hz || x == (x0 < 0 ? x0 : x1);
				if (garden && edge) d.add(x, 1, z, Brick.of(Stuff.PLANKS, Shape.FENCE));
				else if (garden && (x + z & 1) == 0) d.add(x, 1, z, Brick.of(Stuff.FLOWER));
			}
		}
		if (garden) return;
		int corner = x0 < 0 ? x0 : x1;
		for (int y = 1; y <= 3; y++) d.set(corner, y, hz, y == 3 && !look.region().isDry() ? Brick.of(Stuff.BEAM, Side.UP) : Brick.of(Stuff.PLANKS, Shape.FENCE));
		for (int x = x0; x <= x1; x++) {
			for (int z = back + 1; z <= hz; z++) {
				boolean rim = z == hz;
				d.add(x, 4, z, rim ? Brick.of(Stuff.ROOF, Shape.SLAB) : Brick.of(Stuff.ROOF, Shape.SLAB));
			}
		}
		for (int x = x0 + 1; x < x1; x++) d.add(x, 1, back + 1, Brick.of(Stuff.PLANKS, Shape.STAIR, Side.NORTH));
	}

	/** Stands outside the wall, with smoke rising from it and a hearth at its foot. */
	static void chimney(Drawing d, Look look, int x, int z, Side in) {
		int top = 0;
		for (int dx = -2; dx <= 5; dx++) {
			for (int y = 40; y > 0; y--) {
				if (d.isFree(x + in.dx() * dx, y, z)) continue;
				top = Math.max(top, y - (dx > 2 ? 1 : 0));
				break;
			}
		}
		top += 2;
		for (int y = -1; y < top; y++) {
			d.set(x, y, z, y > 3 && look.pick(8, 2) == 0 ? Stuff.STONE : Stuff.BASE);
			if (y < 3) {
				d.set(x, y, z + 1, Stuff.BASE);
				d.set(x, y, z - 1, Stuff.BASE);
			}
		}
		d.set(x, 3, z + 1, Stuff.BASE, Shape.STAIR, Side.NORTH);
		d.set(x, 3, z - 1, Stuff.BASE, Shape.STAIR, Side.SOUTH);
		smoke(d, x, top, z);
		// The hearth, one step into the room.
		int hearth = x + in.dx();
		for (int dz = -1; dz <= 1; dz++) for (int y = 1; y <= 3; y++) d.set(hearth, y, z + dz, Stuff.STONE);
		d.set(hearth, 1, z, Brick.of(Stuff.HEARTH, in));
		d.set(hearth, 2, z, Stuff.STONE, Shape.ARCH, in.opposite());
		d.set(hearth, 3, z, Stuff.CARVED);
	}

	/** A chimney pot around a fire. */
	static void smoke(Drawing d, int x, int y, int z) {
		d.set(x, y, z, Stuff.CAMPFIRE);
		for (Side side : new Side[] {Side.NORTH, Side.EAST, Side.SOUTH, Side.WEST}) d.set(x + side.dx(), y, z + side.dz(), Stuff.PLANKS, Shape.SHUTTER, side.opposite());
	}

	private static boolean isSplit(Room hall) { return hall.depth() >= 7 && hall.width() >= 7; }

	private static void inside(Drawing d, Look look, Frame frame, int hx, int hz, int back, int plan, int storeys) {
		Room hall = new Room(-hx + 1, -hz + 1, hx - 1, back - 1, 0);
		boolean dry = look.region().isDry();
		// The steps go up along the north wall, away from the hearth.
		int stairs = hx - 1;
		for (int storey = 1; storey < storeys; storey++) {
			Rooms.flight(d, stairs, (storey - 1) * Frame.STOREY, -hz + 1, Side.WEST, Frame.STOREY, Stuff.PLANKS);
			// Where bedrooms are behind a passage, a rail would close it.
			for (int x = stairs - 2; x <= stairs && !isSplit(hall); x++) d.set(x, storey * Frame.STOREY + 1, -hz + 2, Brick.of(Stuff.PLANKS, Shape.FENCE));
		}
		int top = storeys;
		if (!dry && storeys < 3 && Math.min(hx, hz) >= 4) d.set(0, storeys * Frame.STOREY + 1, -hz + 3, Stuff.LANTERN);
		if (dry) {
			// Up to the roof.
			Rooms.flight(d, stairs, (top - 1) * Frame.STOREY, -hz + 1, Side.WEST, Frame.STOREY, Stuff.PLANKS);
		}
		Rooms.Kept middle = (x, z) -> Math.abs(x) <= 1 && z >= -1 || storeys + (dry ? 1 : 0) > 1 && (z == -hz + 1 && x >= stairs - 4 || z == -hz + 2 && x == stairs);
		if (hx >= 4) Rooms.rug(d, -1, -1, 1, 1, 0);
		// Work is done in the corner by the door, where whoever lives here looks for it.
		List<Rooms.Piece> work = Rooms.workshop(look.kind());
		int bench = plan == 1 ? -1 : -hx + 1, front = hz - 1;
		if (plan == 1) work.getFirst().place(d, -hx + 1, 0, back - 1, Side.EAST);
		else work.getFirst().place(d, bench, 0, front, Side.EAST);
		Rooms.line(d, hall, work.subList(1, work.size()), hall.width() + 2, 2, middle);
		if (look.kind() != Kind.KITCHEN) Rooms.line(d, hall, Rooms.COOKING, 2 * hall.width() + 2 * hall.depth() - 8, 1, middle);
		if (storeys == 1) Rooms.line(d, hall, List.of(Rooms.BED), 0, 1, middle);
		if (plan != 0) Rooms.line(d, new Room(plan == 1 ? -1 : -hx + 1, back, plan == 1 ? hx - 1 : 1, hz - 1, 0), Rooms.LIVING, 3, 2, (x, z) -> middle.keeps(x, z) || z == back);
		Rooms.light(d, hall, 3, Stuff.LANTERN);
		for (int storey = 1; storey < storeys; storey++) {
			int y = storey * Frame.STOREY;
			Room upstairs = new Room(hall.x0(), hall.z0(), hall.x1(), hall.z1(), y);
			boolean split = isSplit(hall);
			if (split) {
				// A passage by the stairs, and two bedrooms behind it.
				int wall = -hz + 3;
				for (int x = hall.x0(); x <= hall.x1(); x++) for (int up = 1; up <= 3; up++) d.set(x, y + up, wall, Stuff.PLANKS);
				for (int z = wall; z <= hall.z1(); z++) for (int up = 1; up <= 3; up++) d.set(0, y + up, z, up == 1 ? Stuff.PLANKS : Stuff.PLASTER);
				for (int side = -1; side <= 1; side += 2) {
					int at = side * 2;
					d.set(at, y + 1, wall, Stuff.PLANKS, Shape.DOOR, Side.SOUTH);
					d.set(at, y + 2, wall, Stuff.AIR);
					Room bedroom = side < 0 ? new Room(hall.x0(), wall + 1, -1, hall.z1(), y) : new Room(1, wall + 1, hall.x1(), hall.z1(), y);
					Rooms.line(d, bedroom, Rooms.SLEEPING, side < 0 ? 8 : 5, 2, (x, z) -> z <= wall + 1 && Math.abs(x - at) <= 1);
					Rooms.light(d, bedroom, 3, Stuff.LANTERN);
				}
				Rooms.light(d, new Room(hall.x0(), hall.z0(), hall.x1(), wall - 1, y), 3, Stuff.LANTERN);
			} else {
				Rooms.line(d, upstairs, Rooms.SLEEPING, 6, 2, (x, z) -> z <= -hz + 2);
				Rooms.light(d, upstairs, 3, Stuff.LANTERN);
			}
		}
	}
}
