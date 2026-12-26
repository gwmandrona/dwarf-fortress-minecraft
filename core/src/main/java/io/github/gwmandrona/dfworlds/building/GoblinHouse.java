package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.building.Rooms.Room;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayList;
import java.util.List;

/** Homes of goblins: crooked towers of black stone with spikes, and low huts of mud and hide over a frame of bones. */
final class GoblinHouse {
	private static final List<Rooms.Piece> LAIR = List.of(Rooms.BED, Rooms.one(Stuff.CAULDRON), Rooms.one(Stuff.BONE), Rooms.BED, Rooms.one(Stuff.POT), Rooms.two(Stuff.BONE, Stuff.SKULL),
		Rooms.one(Stuff.GRINDSTONE), Rooms.BED);

	private GoblinHouse() {}

	static void draw(Drawing d, Look look, int width, int depth, int storeys) {
		if (storeys > 1) tower(d, look, width / 2, depth / 2, storeys);
		else hut(d, look, width / 2, depth / 2);
	}

	/** Every floor is a little narrower than the one below. */
	static void tower(Drawing d, Look look, int hx, int hz, int storeys) {
		for (int storey = 0; storey < storeys; storey++) {
			int in = Math.min(storey, Math.min(hx, hz) - 3), wx = hx - in, wz = hz - in, y = storey * Frame.STOREY;
			for (int x = -wx; x <= wx; x++) {
				for (int z = -wz; z <= wz; z++) {
					boolean edgeX = Math.abs(x) == wx, edgeZ = Math.abs(z) == wz, corner = edgeX && edgeZ;
					if (storey == 0) d.set(x, -1, z, Stuff.BASE);
					d.set(x, y, z, edgeX || edgeZ ? Stuff.TRIM : Stuff.FLOOR);
					for (int up = 1; up < Frame.STOREY; up++) {
						d.set(x, y + up, z, corner ? Stuff.TRIM : edgeX || edgeZ ? wall(look, x, y + up, z) : Stuff.AIR);
					}
					d.set(x, y + Frame.STOREY, z, edgeX || edgeZ ? Stuff.TRIM : Stuff.FLOOR);
				}
			}
			for (int side = -1; side <= 1; side += 2) {
				// Slits with bars, not in the wall that has the engraving.
				if (!(storey == 0 && side > 0)) d.set(side * wx, y + 2, storey == 0 ? 2 : 0, Stuff.BARS);
				if (storey > 0) d.set(0, y + 2, side * wz, Stuff.BARS);
				// A ledge with teeth where the next floor steps back.
				for (int x = -wx; x <= wx; x++) if (look.pick(x * 5 + storey * 11 + side, 3) > 0) d.set(x, y + Frame.STOREY + 1, side * wz, Stuff.RIDGE, Shape.WALL, Side.SOUTH);
				for (int z = -wz; z <= wz; z++) if (look.pick(z * 7 + storey * 13 + side, 3) > 0) d.set(side * wx, y + Frame.STOREY + 1, z, Stuff.RIDGE, Shape.WALL, Side.SOUTH);
				for (int other = -1; other <= 1; other += 2) spike(d, side * wx, y + Frame.STOREY + 1, other * wz, 2 + look.pick(storey * 4 + side + 2 * other + 9, 3));
			}
		}
		int top = storeys * Frame.STOREY, in = Math.min(storeys - 1, Math.min(hx, hz) - 3), wx = hx - in - 1, wz = hz - in - 1;
		for (int step = 0; step <= Math.min(wx, wz); step++) {
			for (int x = -wx + step; x <= wx - step; x++) {
				for (int z = -wz + step; z <= wz - step; z++) {
					for (int twice = 1; twice <= 2; twice++) d.set(x, top + 2 * step + twice, z, twice == 1 ? Stuff.ROOF : Stuff.RIDGE);
				}
			}
		}
		spike(d, 0, top + 2 * Math.min(wx, wz) + 3, 0, 3);
		door(d, look, hz);
		for (int storey = 0; storey < storeys; storey++) {
			int narrow = Math.min(storey, Math.min(hx, hz) - 3);
			Room room = new Room(-hx + narrow + 1, -hz + narrow + 1, hx - narrow - 1, hz - narrow - 1, storey * Frame.STOREY);
			if (storey > 0) ladder(d, -hx + narrow + 1, -hz + narrow + 1, room.y());
			int lowest = storey;
			Rooms.line(d, room, storey == 0 ? forged(look) : LAIR, room.width() + 1, 2, (x, z) -> lowest == 0 && Math.abs(x) <= 1 && z >= -1 || x <= -hx + narrow + 3 && z <= -hz + narrow + 3);
			Rooms.light(d, room, 3, Stuff.SOUL_LANTERN);
		}
	}

	private static List<Rooms.Piece> forged(Look look) {
		return look.kind() == Kind.HOME ? List.of(Rooms.one(Stuff.TABLE), Rooms.one(Stuff.CAULDRON), Rooms.one(Stuff.BONE), Rooms.one(Stuff.POT), Rooms.two(Stuff.BONE, Stuff.SKULL), Rooms.one(Stuff.FURNACE)) : Rooms.workshop(look.kind());
	}

	/** In the back corner, through the floor. */
	static void ladder(Drawing d, int x, int z, int floor) {
		for (int y = floor - Frame.STOREY + 1; y <= floor; y++) {
			Side away = Side.EAST;
			for (Side side : new Side[] {Side.SOUTH, Side.EAST}) {
				Brick wall = d.get(x - side.dx(), y, z - side.dz());
				if (wall != null && wall.isSolid() && wall.shape() == Shape.FULL) away = side;
			}
			// Where there is a window, or no wall at all.
			Brick wall = d.get(x - away.dx(), y, z - away.dz());
			if (wall == null || !wall.isSolid() || wall.shape() != Shape.FULL) d.set(x - away.dx(), y, z - away.dz(), Stuff.TRIM);
			d.set(x, y, z, Brick.of(Stuff.LADDER, away));
		}
	}

	/** Built by many hands out of whatever they had. */
	static Stuff wall(Look look, int x, int y, int z) {
		int stone = look.pick(x * 91 + y * 7 + z * 47, 12);
		return stone == 0 ? Stuff.SCORCHED : stone < 4 ? Stuff.BASE : stone == 4 ? Stuff.OVERGROWN : Stuff.PLASTER;
	}

	static void spike(Drawing d, int x, int y, int z, int height) {
		for (int up = 0; up < height; up++) d.set(x, y + up, z, up < height - 1 && height > 3 ? Brick.of(Stuff.TRIM) : Brick.of(Stuff.TRIM, Shape.WALL));
	}

	static void door(Drawing d, Look look, int hz) {
		for (int side = -1; side <= 1; side += 2) {
			for (int y = 1; y <= 3; y++) d.set(side, y, hz, Stuff.TRIM);
			d.set(side * 2, 1, hz + 1, Stuff.BASE);
			d.set(side * 2, 2, hz + 1, look.pick(41, 2) == 0 ? Brick.of(Stuff.SKULL, Side.UP) : Brick.of(Stuff.SOUL_FIRE));
		}
		d.set(0, 0, hz, Stuff.BASE);
		d.set(0, 1, hz, Stuff.PLANKS, Shape.DOOR, Side.SOUTH);
		d.set(0, 2, hz, Stuff.AIR);
		d.set(0, 3, hz, Stuff.CARVED);
	}

	/** A round wall of rough stone under a hide that is stretched over ribs. */
	private static void hut(Drawing d, Look look, int hx, int hz) {
		for (int x = -hx; x <= hx; x++) {
			for (int z = -hz; z <= hz; z++) {
				double out = Math.sqrt((double) x * x / ((hx + 0.3) * (hx + 0.3)) + (double) z * z / ((hz + 0.3) * (hz + 0.3)));
				if (out > 1.02 && !(Math.abs(x) <= 2 && z == hz)) continue;
				boolean wall = !inside(x + 1, z, hx, hz) || !inside(x - 1, z, hx, hz) || !inside(x, z + 1, hx, hz) || !inside(x, z - 1, hx, hz);
				d.set(x, -1, z, Stuff.BASE);
				d.set(x, 0, z, wall ? Stuff.BASE : look.pick(x * 3 + z * 5, 4) == 0 ? Stuff.MUD : Stuff.EARTH);
				for (int y = 1; y <= 3; y++) d.set(x, y, z, wall ? y < 3 ? wall(look, x, y, z) : Stuff.MUD : Stuff.AIR);
				int roof = 4 + (int) Math.round((1 - out) * Math.min(hx, hz) * 0.9);
				boolean rib = x == 0 || z == 0 || Math.abs(x) == Math.abs(z);
				for (int y = 4; y < roof; y++) d.set(x, y, z, wall ? Stuff.MUD : Stuff.AIR);
				d.set(x, roof, z, rib ? Brick.of(Stuff.BONE, Math.abs(x) > Math.abs(z) ? Side.EAST : Side.SOUTH) : Brick.of(look.pick(x * 11 + z * 3, 5) == 0 ? Stuff.COLORS : Stuff.MUD));
				// Nothing shows through between two steps of the roof.
				if (!wall) d.set(x, roof - 1, z, roof > 4 ? Stuff.MUD : Stuff.AIR);
			}
		}
		int top = 4 + (int) Math.round(Math.min(hx, hz) * 0.9);
		spike(d, 0, top + 1, 0, 3);
		for (int side = -1; side <= 1; side += 2) spike(d, side * hx, 4, 0, 2);
		d.set(hx, 1, 0, Stuff.BASE);
		d.set(hx, 3, 0, Stuff.BASE);
		door(d, look, hz);
		Room room = new Room(-hx + 1, -hz + 1, hx - 1, hz - 1, 0);
		// Along the walls that are straight.
		List<Rooms.Piece> pieces = new ArrayList<>(LAIR);
		pieces.add(0, Rooms.workshop(look.kind()).getFirst());
		Rooms.line(d, room, pieces, room.width() + 2, 1, (x, z) -> Math.abs(x) <= 1 && z >= -1);
		d.hang(0, 3, 0, Stuff.SOUL_LANTERN);
	}

	private static boolean inside(int x, int z, int hx, int hz) {
		return (double) x * x / ((hx + 0.3) * (hx + 0.3)) + (double) z * z / ((hz + 0.3) * (hz + 0.3)) <= 1.02 * 1.02;
	}
}
