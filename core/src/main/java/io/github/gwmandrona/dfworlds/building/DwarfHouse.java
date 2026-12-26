package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.building.Rooms.Room;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.List;

/** Homes of dwarves who live above ground: a mound of earth behind a stone front, with a cellar where they sleep. */
final class DwarfHouse {
	private static final int CELLAR = -Frame.STOREY;

	private DwarfHouse() {}

	static void draw(Drawing d, Look look, int width, int depth, boolean cellar) {
		int hx = width / 2, hz = depth / 2;
		mound(d, look, hx, hz);
		chamber(d, look, hx, hz, 0);
		if (cellar) chamber(d, look, hx, hz, CELLAR);
		front(d, look, hx, hz);
		// The fire is in the west wall, under a chimney that comes out of the grass.
		int z = -hz + 4;
		for (int y = 1; y <= 9; y++) d.set(-hx, y, z, y > 4 ? Stuff.BASE : Stuff.STONE);
		d.set(-hx, 1, z, Brick.of(Stuff.HEARTH, Side.EAST));
		d.set(-hx, 2, z, Stuff.CARVED);
		HumanHouse.smoke(d, -hx, 10, z);

		Room room = new Room(-hx + 1, -hz + 1, hx - 1, hz - 1, 0);
		Rooms.Kept middle = (x, at) -> Math.abs(x) <= 1 && at >= -1 || cellar && (at == -hz + 1 && x >= hx - 6 || at == -hz + 2 && x == hx - 1) || x == -hx + 1 && Math.abs(at - z) <= 1;
		if (cellar) {
			Rooms.flight(d, hx - 5, CELLAR, -hz + 1, Side.EAST, Frame.STOREY, Stuff.STONE);
			for (int x = hx - 5; x <= hx - 3; x++) d.set(x, 1, -hz + 2, Brick.of(Stuff.TRIM, Shape.WALL));
		}
		List<Rooms.Piece> work = Rooms.workshop(look.kind());
		work.getFirst().place(d, -hx + 1, 0, hz - 1, Side.EAST);
		Rooms.line(d, room, work.subList(1, work.size()), room.width() + 2, 2, middle);
		if (look.kind() != Kind.KITCHEN) Rooms.line(d, room, Rooms.COOKING, 0, 1, middle);
		if (hx >= 5) Rooms.rug(d, -1, -1, 1, 1, 0);
		Rooms.light(d, room, 3, Stuff.LANTERN);
		if (cellar) {
			Room below = new Room(room.x0(), room.z0(), room.x1(), room.z1(), CELLAR);
			Rooms.line(d, below, Rooms.SLEEPING, room.width() + 3, 2, (x, at) -> at <= -hz + 2 && x >= hx - 7);
			Rooms.line(d, below, List.of(Rooms.one(Stuff.POT), Rooms.two(Stuff.POT, Stuff.AIR), Rooms.SHELVES, Rooms.LARDER), 0, 1, (x, at) -> at <= -hz + 2 && x >= hx - 7);
			Rooms.light(d, below, 3, Stuff.LANTERN);
		} else {
			Rooms.line(d, room, List.of(Rooms.BED), room.width() + 1, 1, middle);
		}
	}

	/** Earth against the walls and over the roof, with grass and flowers on it. */
	private static void mound(Drawing d, Look look, int hx, int hz) {
		for (int x = -hx - 1; x <= hx + 1; x++) {
			for (int z = -hz - 1; z < hz; z++) {
				int inX = hx + 1 - Math.abs(x), inZ = z + hz + 1, in = Math.min(inX, inZ);
				if (inX + inZ == 0) continue;
				int salt = x * 37 + z * 101;
				int top = switch (in) {
					case 0 -> inX + inZ < 3 ? 1 : 2 + look.pick(salt, 2);
					case 1 -> 5;
					case 2 -> 5 + look.pick(salt, 2);
					default -> 6;
				};
				d.set(x, -1, z, Stuff.EARTH);
				for (int y = 0; y < top; y++) d.set(x, y, z, Stuff.EARTH);
				d.set(x, top, z, Stuff.TURF);
				int plant = look.pick(salt + 5, 9);
				if (plant < 3) d.set(x, top + 1, z, plant == 0 ? Stuff.FLOWER : Stuff.GRASS);
			}
		}
	}

	/** A room lined with stone, with pillars in the walls and a vaulted ceiling. */
	static void chamber(Drawing d, Look look, int hx, int hz, int y) {
		for (int x = -hx; x <= hx; x++) {
			for (int z = -hz; z <= hz; z++) {
				boolean edgeX = Math.abs(x) == hx, edgeZ = Math.abs(z) == hz, edge = edgeX || edgeZ;
				boolean pillar = edge && (edgeX && edgeZ || Math.floorMod(edgeX ? z : x, 3) == 0);
				d.set(x, y, z, edge ? Stuff.BASE : Stuff.FLOOR);
				for (int up = 1; up <= 3; up++) d.set(x, y + up, z, !edge ? Stuff.AIR : pillar ? Stuff.TRIM : up == 1 ? Stuff.BASE : Stuff.STONE);
				d.set(x, y + 4, z, edge ? Stuff.TRIM : Stuff.STONE);
				if (y < 0) d.set(x, y - 1, z, Stuff.BASE);
			}
		}
		// Ribs that carry the ceiling.
		for (int z = -hz + 3; z <= hz - 2; z += 3) {
			d.set(-hx + 1, y + 3, z, Stuff.TRIM, Shape.ARCH, Side.WEST);
			d.set(hx - 1, y + 3, z, Stuff.TRIM, Shape.ARCH, Side.EAST);
		}
	}

	private static void front(Drawing d, Look look, int hx, int hz) {
		for (int x = -hx; x <= hx; x++) {
			int top = 5 + Math.max(0, (hx - 1 - Math.abs(x)) / 2);
			boolean pillar = Math.abs(x) == hx || Math.abs(x) == 2;
			d.set(x, -1, hz, Stuff.BASE);
			for (int y = 0; y <= top; y++) d.set(x, y, hz, y == 0 ? Stuff.BASE : pillar ? Stuff.TRIM : y == 4 ? Stuff.TRIM : Stuff.STONE);
			boolean step = Math.abs(x) < hx && 5 + Math.max(0, (hx - 2 - Math.abs(x)) / 2) < top;
			d.set(x, top + 1, hz, step ? Brick.of(Stuff.ROOF, Shape.STAIR, x < 0 ? Side.EAST : Side.WEST) : Brick.of(Stuff.ROOF, Shape.SLAB));
			if (pillar && Math.abs(x) == hx) d.set(x, 1, hz + 1, Stuff.TRIM, Shape.STAIR, Side.NORTH);
		}
		int window = hx >= 5 ? 4 : 3;
		for (int side = -1; side <= 1; side += 2) {
			d.set(side * window, 2, hz, Stuff.GLASS);
			d.set(side * window, 1, hz, Stuff.CARVED);
			d.set(side * window, 3, hz, Stuff.CARVED);
			// Lamps on posts beside the door.
			d.set(side * 2, 0, hz + 1, Stuff.BASE);
			d.set(side * 2, 1, hz + 1, Stuff.TRIM, Shape.WALL, Side.SOUTH);
			d.set(side * 2, 2, hz + 1, Brick.of(Stuff.LANTERN, Side.SOUTH));
			d.set(side, 1, hz, Stuff.TRIM);
			d.set(side, 2, hz, Stuff.TRIM);
			d.set(side, 3, hz, Stuff.TRIM);
		}
		d.set(0, 1, hz, Stuff.PLANKS, Shape.DOOR, Side.SOUTH);
		d.set(0, 2, hz, Stuff.AIR);
		d.set(0, 3, hz, Stuff.CARVED);
		if (hx >= 5) d.set(0, 6, hz, Stuff.CARVED);
	}
}
