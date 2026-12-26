package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.building.Mass.Roof;
import io.github.gwmandrona.dfworlds.building.Rooms.Room;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayList;
import java.util.List;

/** Temples, shrines, tombs, towers and the gates of mountain halls: buildings of stone that are meant to outlast people. */
final class Sanctum extends Landmark {
	private static final Side[] ROUND = {Side.NORTH, Side.EAST, Side.SOUTH, Side.WEST};

	Sanctum(Drawing d, Look look, int width, int depth, int storeys) { super(d, look, width, depth, storeys); }

	private void altar(int north) {
		int z = -hz + 2;
		for (int x = -2; x <= 2; x++) for (int at = z - 1; at <= z + 1; at++) if (d.stuff(x, 0, at) == Stuff.FLOOR) d.set(x, 0, at, Math.abs(x) == 2 || at == z + 1 ? Stuff.CARVED : Stuff.COLORS);
		d.set(0, 1, z, Stuff.ALTAR);
		for (int side = -1; side <= 1; side += 2) {
			if (d.isFree(side * 2, 1, z)) d.set(side * 2, 1, z, Brick.of(Stuff.TRIM, Shape.WALL)).set(side * 2, 2, z, Stuff.CANDLE);
			banner(side, 3, north, Side.SOUTH);
		}
	}

	/** Rows of benches that look to the altar. */
	private void pews(int from, int to, int reach) {
		for (int z = from; z <= to; z += 2) {
			if (Math.abs(z) <= 1) continue;
			for (int side = -1; side <= 1; side += 2) for (int x = 2; x <= reach; x++) if (d.isFree(side * x, 1, z) && d.isSolid(side * x, 0, z)) d.set(side * x, 1, z, Stuff.PLANKS, Shape.STAIR, Side.SOUTH);
		}
	}

	void temple() {
		if (look.culture() == Culture.ELF && hx == hz && hx <= 6) {
			grove();
			return;
		}
		boolean large = hz > 8;
		List<Mass> masses = new ArrayList<>();
		int front = hz - (large ? 6 : 3), nave = large ? 5 : hx - 1;
		masses.add(new Mass(-nave, -hz + (large ? 0 : 1), nave, front + (large ? 1 : 0), storeys, roof(Roof.ALONG_Z)));
		if (large) {
			masses.add(new Mass(-nave - 4, -hz + 4, nave + 4, front - 1, Math.max(1, storeys - 2), roof(Roof.ALONG_Z)));
			int arm = Math.min(hx - 1, nave + 7);
			masses.add(new Mass(-arm, -5, arm, 5, Math.max(1, storeys - 1), roof(Roof.ALONG_X)));
		}
		// The tower over the door.
		int half = large ? 3 : 2;
		masses.add(new Mass(-half, hz - 2 * half, half, hz, storeys + (large ? 2 : 1), look.culture() == Culture.DWARF ? Roof.FLAT : roof(Roof.HIP)));
		raise(Frame.stoneStyle(look), masses);
		door();
		buttresses(hx, 5, 0);
		if (!large) buttresses(hx, 5, -3, 2);
		// A rose window over the door.
		int rose = STOREY + 3;
		for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) if (Math.abs(x) + Math.abs(y) < 2 || large) d.set(x, rose + y, hz, look.culture() == Culture.GOBLIN ? Stuff.BARS : Stuff.GLASS);
		for (int storey = 1; storey < storeys; storey++) open(storey, -nave + 1, -hz + 1, nave - 1, hz - 2 * half - 1);
		if (large) for (int storey = 1; storey < storeys - 1; storey++) open(storey, -hx, -4, hx, 4);
		int z0 = -hz + (large ? 1 : 2);
		if (large) {
			for (int side = -1; side <= 1; side += 2) for (int z = z0 + 3; z < front; z += 4) if (Math.abs(z) > 1) column(side * nave, z, 0, STOREY);
			pews(-5, front - 1, nave - 2);
			for (int z = -8; z <= front - 2; z += 7) chandelier(0, 6, z);
			for (int side = -1; side <= 1; side += 2) for (int z = -3; z <= 3; z += 6) d.hang(side * (nave + 3), 3, z, lamp());
			Rooms.line(d, new Room(-nave - 3, -hz + 5, nave + 3, front - 2, 0), List.of(Rooms.PLANT, Rooms.two(Stuff.TRIM, Stuff.CANDLE), Rooms.SHELVES, Rooms.PLANT, Rooms.one(Stuff.GRAVE), Rooms.two(Stuff.TRIM, Stuff.CANDLE)), 25, 2, (x, z) -> Math.abs(x) <= nave);
		} else {
			pews(-1, front - 1, nave - 2);
			chandelier(0, storeys > 1 ? 5 : 3, 0);
			for (int side = -1; side <= 1; side += 2) d.hang(side * (nave - 1), 3, -hz + 2, lamp());
		}
		altar(z0);
		bell(half, storeys + (large ? 1 : 0));
		ornaments();
	}

	/** The top room of the tower is open to the wind, and a ladder leads up to it. */
	private void bell(int half, int storey) {
		int y = storey * STOREY, middle = hz - half;
		for (int side = -1; side <= 1; side += 2) {
			for (int along = -half + 1; along < half; along++) {
				for (int up = 1; up <= 2; up++) {
					d.set(along, y + up, middle + side * half, up == 1 ? Brick.of(Stuff.TRIM, Shape.WALL) : Brick.AIR);
					d.set(side * half, y + up, middle + along, up == 1 ? Brick.of(Stuff.TRIM, Shape.WALL) : Brick.AIR);
				}
			}
		}
		d.set(0, y + 3, middle, Stuff.BELL);
		for (int level = 1; level <= storey; level++) GoblinHouse.ladder(d, -half + 1, hz - 1, level * STOREY);
		d.hang(half - 1, y + 3, hz - 1, lamp());
		if (storey > 1) d.hang(0, STOREY + 3, middle, lamp());
	}

	/** Elves pray under a living tree. */
	private void grove() {
		ElfHouse.hollow(d, look, hx, storeys);
		altar(-hz + 1);
		pews(-1, 3, 3);
		for (int side = -1; side <= 1; side += 2) d.hang(side * 3, 4, 0, Stuff.LANTERN);
		d.set(hx, 1, 0, Brick.of(Stuff.TIMBER, Side.SOUTH));
		d.set(hx, 3, 0, Brick.of(Stuff.TIMBER, Side.SOUTH));
	}

	/** Four pillars and a small room for one god. */
	void shrine() {
		Frame.Style style = Frame.stoneStyle(look);
		raise(style, List.of(new Mass(-hx, -hz, hx, hz, 1, look.culture() == Culture.DWARF ? Roof.HIP : roof(Roof.HIP))));
		door();
		altar(-hz + 1);
		for (int side = -1; side <= 1; side += 2) {
			// Steps of stone and a statue of nobody in particular.
			d.set(side * (hx - 1), 1, 1, Stuff.TRIM, Shape.WALL, Side.SOUTH);
			d.set(side * (hx - 1), 2, 1, Stuff.CANDLE);
			if (d.isFree(side * (hx - 1), 1, hz - 1)) d.set(side * (hx - 1), 1, hz - 1, Stuff.PLANT);
		}
		d.hang(0, 3, 0, lamp());
		ornaments();
	}

	/** A small house for the dead, over a crypt where they lie. */
	void tomb() {
		int body = hx - 2, crypt = -6;
		// The crypt first, because the stair opens its ceiling.
		for (int x = -hx; x <= hx; x++) {
			for (int z = -hz; z <= hz; z++) {
				boolean edge = Math.abs(x) == hx || Math.abs(z) == hz;
				d.set(x, crypt - 1, z, Stuff.BASE);
				d.set(x, crypt, z, edge ? Stuff.BASE : (x + z & 1) == 0 ? Stuff.FLOOR : Stuff.STONE);
				for (int y = crypt + 1; y < -1; y++) d.set(x, y, z, edge ? Math.floorMod(x + z, 4) == 0 ? Stuff.TRIM : Stuff.STONE : Stuff.AIR);
				d.set(x, -1, z, Stuff.STONE);
				d.set(x, 0, z, Math.max(Math.abs(x), Math.abs(z)) == hx ? Stuff.BASE : Stuff.STONE);
			}
		}
		raise(Frame.stoneStyle(look), List.of(new Mass(-body, -hz + 2, body, hz - 2, 1, roof(Roof.ALONG_Z)), new Mass(-2, hz - 4, 2, hz, 1, roof(Roof.ALONG_Z))));
		door();
		buttresses(hx, 3, 0);
		for (int x = body + 1; x < hx; x++) for (int side = -1; side <= 1; side += 2) buttress(side * x, 0, side > 0 ? Side.EAST : Side.WEST, 3);
		for (int side = -1; side <= 1; side += 2) {
			// Columns before the front, and yews beside them.
			for (int x = 3; x <= body; x += 2) column(side * x, hz - 1, 0, STOREY);
			for (int x = 3; x <= body; x++) d.add(side * x, STOREY, hz - 1, Brick.of(Stuff.TRIM, Shape.SLAB));
			d.set(side * hx, 1, hz, Stuff.TRIM, Shape.WALL, Side.SOUTH).set(side * hx, 2, hz, lamp());
			d.set(side * hx, 1, -hz, Stuff.TRIM, Shape.WALL, Side.SOUTH).set(side * hx, 2, -hz, lamp());
		}
		// The stair down is at the back.
		int z = -hz + 3;
		for (int y = -1; y <= 0; y++) for (int x = -body + 1; x <= -body + 6; x++) d.set(x, y, z, Stuff.AIR);
		Rooms.flight(d, body - 1 - 6 + 1, crypt, z, Side.EAST, 6, Stuff.STONE);
		for (int x = -body + 1; x <= body - 1; x++) if (d.isFree(x, 0, z) && d.isSolid(x, 0, z + 1)) d.set(x, 1, z + 1, Brick.of(Stuff.TRIM, Shape.WALL));
		d.set(body - 1, 1, z + 1, Stuff.AIR);
		d.set(body - 1, 0, z, Stuff.STONE, Shape.STAIR, Side.EAST);
		for (int side = -1; side <= 1; side += 2) {
			for (int row = -1; row <= 3; row += 2) {
				d.set(side * (hx - 2), crypt + 1, row, Stuff.GRAVE).set(side * (hx - 3), crypt + 1, row, Stuff.TRIM, Shape.SLAB, Side.SOUTH);
				d.set(side * (hx - 1), crypt + 1, row, Stuff.CARVED);
				if (look.pick(60 + row + side, 2) == 0) d.set(side * (hx - 2), crypt + 2, row, Brick.of(Stuff.SKULL, Side.UP));
				else d.set(side * (hx - 2), crypt + 2, row, Stuff.CANDLE);
			}
			d.set(side * 3, 1, 1, Stuff.GRAVE);
			d.set(side * 3, 1, 2, Stuff.TRIM, Shape.SLAB, Side.SOUTH);
			d.set(side * 3, 2, 1, Stuff.CANDLE);
			d.hang(side * 2, -3, 1, Stuff.SOUL_LANTERN);
			d.set(side * 3, crypt + 1, hz - 1, Stuff.BONE);
		}
		d.set(0, crypt + 1, hz - 1, Stuff.GRAVE).set(0, crypt + 2, hz - 1, Stuff.GOLD);
		d.hang(0, 3, 0, Stuff.SOUL_LANTERN);
		ornaments();
	}

	private static boolean within(int x, int z, double radius) { return x * x + z * z <= radius * radius; }

	private static boolean isRim(int x, int z, double radius) {
		return within(x, z, radius) && !(within(x + 1, z, radius) && within(x - 1, z, radius) && within(x, z + 1, radius) && within(x, z - 1, radius));
	}

	/** Round, narrower in the middle than at its foot, with a wide top room under a pointed roof. */
	void tower() {
		if (look.culture() == Culture.ELF) {
			ElfHouse.hollow(d, look, hx, storeys);
			for (int storey = 1; storey < storeys; storey++) for (int x = -hx; x <= hx; x++) for (int z = -hz; z <= hz; z++) {
				if (within(x, z, hx - 0.6)) d.set(x, storey * STOREY, z, Stuff.FLOOR);
			}
		} else {
			for (int storey = 0; storey < storeys; storey++) drum(storey);
			cone();
			door();
			buttresses(hx, 6, 0);
			for (Side side : new Side[] {Side.NORTH, Side.EAST, Side.WEST}) if (side != Side.EAST) buttress(side.dx() * hx, side.dz() * hz, side, 6);
		}
		speaker();
		List<List<Rooms.Piece>> floors = List.of(
			List.of(Rooms.SHELVES, Rooms.one(Stuff.POT), Rooms.BENCH, Rooms.SHELVES, Rooms.BENCH, Rooms.one(Stuff.POT)),
			List.of(Rooms.SHELVES, Rooms.SHELVES, Rooms.TABLE, Rooms.CHAIR, Rooms.SHELVES, Rooms.SHELVES, Rooms.SHELVES),
			List.of(Rooms.one(Stuff.STILL), Rooms.one(Stuff.CAULDRON), Rooms.two(Stuff.BONE, Stuff.SKULL), Rooms.TABLE, Rooms.one(Stuff.FURNACE), Rooms.LARDER),
			List.of(Rooms.two(Stuff.IRON, Stuff.SKULL), Rooms.one(Stuff.ANVIL), Rooms.one(Stuff.POT), Rooms.one(Stuff.BONE), Rooms.one(Stuff.GRINDSTONE)),
			Rooms.SLEEPING, List.of(Rooms.one(Stuff.MAPS), Rooms.SHELVES, Rooms.TABLE, Rooms.CHAIR, Rooms.SHELVES, Rooms.PLANT));
		for (int storey = 1; storey < storeys; storey++) Rooms.flight(d, 2, (storey - 1) * STOREY, -3, Side.WEST, STOREY, steps());
		for (int storey = 0; storey < storeys; storey++) {
			ElfHouse.around(d, storey == storeys - 1 ? hx : hx - (storey > 0 && look.culture() != Culture.ELF ? 1 : 0), storey * STOREY, floors.get(storey == storeys - 1 ? 5 : storey % 5), (x, z) -> z <= -2 && Math.abs(x) <= 3);
			d.hang(0, storey * STOREY + 3, 1, look.culture() == Culture.HUMAN || look.culture() == Culture.GOBLIN ? Stuff.SOUL_LANTERN : lamp());
		}
	}

	private void speaker() {
		d.set(0, 1, -hz + 2, Brick.of(Stuff.LECTERN, Side.SOUTH));
	}

	private void drum(int storey) {
		boolean top = storey == storeys - 1;
		double radius = (storey == 0 || top ? hx : hx - 1) + 0.3, next = (storey + 1 == storeys - 1 || top ? hx : hx - 1) + 0.3;
		int y = storey * STOREY;
		for (int x = -hx; x <= hx; x++) {
			for (int z = -hz; z <= hz; z++) {
				if (!within(x, z, Math.max(radius, next))) continue;
				if (within(x, z, radius)) {
					boolean rim = isRim(x, z, radius);
					if (storey == 0) d.set(x, -1, z, Stuff.BASE);
					d.set(x, y, z, rim ? storey == 0 ? Stuff.BASE : Stuff.TRIM : Stuff.FLOOR);
					boolean window = rim && storey > 0 && (x == 0 || z == 0 || top && Math.abs(Math.abs(x) - Math.abs(z)) <= 1);
					for (int up = 1; up < STOREY; up++) {
						d.set(x, y + up, z, !rim ? Stuff.AIR : window && up > 1 ? look.culture() == Culture.GOBLIN ? Stuff.BARS : Stuff.GLASS : storey == 0 && up == 1 ? Stuff.BASE
							: look.pick(x * 7 + z * 31 + (y + up) * 3, 9) == 0 ? Stuff.OVERGROWN : top ? Stuff.PLASTER : Stuff.STONE);
					}
					d.set(x, y + STOREY, z, rim ? Stuff.TRIM : Stuff.FLOOR);
				} else if (storey + 1 == storeys - 1 && isRim(x, z, next)) {
					// What carries the wide room at the top.
					Side in = Math.abs(x) >= Math.abs(z) ? x > 0 ? Side.WEST : Side.EAST : z > 0 ? Side.NORTH : Side.SOUTH;
					d.set(x, y + STOREY - 1, z, Stuff.TRIM, Shape.ARCH, in);
				}
			}
		}
		// The first ledge.
		if (storey == 0 && storeys > 1) for (int x = -hx; x <= hx; x++) for (int z = -hz; z <= hz; z++) if (isRim(x, z, radius) && !within(x, z, next)) d.set(x, STOREY + 1, z, Stuff.TRIM, Shape.SLAB, Side.SOUTH);
	}

	private void cone() {
		int y = storeys * STOREY + 1;
		if (look.culture() == Culture.DWARF || isDry()) {
			for (int x = -hx; x <= hx; x++) for (int z = -hz; z <= hz; z++) if (isRim(x, z, hx + 0.3)) {
				d.set(x, y, z, Stuff.TRIM);
				if ((x + z & 1) == 0) d.set(x, y + 1, z, Stuff.TRIM, Shape.WALL, Side.SOUTH);
			}
			return;
		}
		double radius = hx + 0.9;
		for (int up = 0; radius > 0.4; up++, radius -= up % 2 == 0 ? 0.35 : 0.75) {
			for (int x = -hx - 1; x <= hx + 1; x++) for (int z = -hz - 1; z <= hz + 1; z++) {
				if (!within(x, z, radius)) continue;
				d.set(x, y + up, z, within(x, z, radius - 1.6) ? Stuff.AIR : up == 0 ? Stuff.RIDGE : Stuff.ROOF);
			}
			if (radius <= 1.1) d.set(0, y + up + 1, 0, Stuff.TRIM, Shape.WALL, Side.SOUTH).set(0, y + up + 2, 0, lamp());
		}
	}

	/** Two towers and an arch in front of a stair into the mountain. The middle stays free for the stair. */
	void gate() {
		List<Mass> masses = new ArrayList<>();
		masses.add(new Mass(-hx + 1, -hz, hx - 1, hz - 1, 2, Roof.FLAT));
		for (int side = -1; side <= 1; side += 2) masses.add(new Mass(Math.min(side * hx, side * (hx - 3)), hz - 4, Math.max(side * hx, side * (hx - 3)), hz, 4, Roof.FLAT));
		masses.add(new Mass(-hx + 3, hz - 2, hx - 3, hz, 3, Roof.FLAT));
		raise(Frame.stoneStyle(look), masses);
		for (int storey = 1; storey < 2; storey++) open(storey, -hx + 2, -hz + 1, hx - 2, hz - 1);
		// The arch over the door, one stone deeper with each step.
		for (int x = -2; x <= 2; x++) {
			for (int y = 1; y <= 8; y++) {
				boolean inside = Math.abs(x) <= 1 && y <= 6 || Math.abs(x) <= 1 && y == 7 && x == 0;
				d.set(x, y, hz, inside ? Brick.of(y <= 3 ? Stuff.TRIM : Stuff.CARVED) : Brick.of(Stuff.TRIM));
			}
		}
		door();
		for (int side = -1; side <= 1; side += 2) {
			banner(side * 2, 7, hz + 1, Side.SOUTH);
			banner(side * (hx - 1), 11, hz + 1, Side.SOUTH);
			column(side * (hx - 2), 0, 0, 2 * STOREY);
			column(side * (hx - 2), -hz + 1, 0, 2 * STOREY);
			d.hang(side * (hx - 2), 4, hz - 1, lamp());
			// A fire on each tower that can be seen from far away.
			d.set(side * (hx - 1), 17, hz - 2, Stuff.TRIM).set(side * (hx - 1), 18, hz - 2, Stuff.CAMPFIRE);
			d.hang(side * 4, 5, -3, lamp());
			d.set(side * hx, 0, 0, Stuff.BASE);
		}
		d.set(0, 8, hz, Stuff.GOLD);
		buttresses(hx, 6, 0, -4);
		ornaments();
	}
}
