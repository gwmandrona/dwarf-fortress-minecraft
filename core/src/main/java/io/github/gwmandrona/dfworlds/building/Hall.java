package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.building.Mass.Roof;
import io.github.gwmandrona.dfworlds.building.Rooms.Kept;
import io.github.gwmandrona.dfworlds.building.Rooms.Room;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayList;
import java.util.List;

/** Taverns, libraries, markets, guildhalls, mead halls and keeps: large houses where many people come together. */
final class Hall extends Landmark {
	private static final List<Rooms.Piece> GUEST = List.of(Rooms.BED, Rooms.DRESSER, Rooms.PLANT, Rooms.CHAIR);

	Hall(Drawing d, Look look, int width, int depth, int storeys) { super(d, look, width, depth, storeys); }

	/** A body one block in from the edge of the plot, with a porch that reaches to it, and wings if there is room for them. */
	private List<Mass> body(int body, int high, Roof main) {
		List<Mass> masses = new ArrayList<>();
		if (hx > 10) {
			masses.add(new Mass(-body, -hz + 1, body, hz - 1, high, roof(Roof.ALONG_Z)));
			masses.add(new Mass(-hx + 1, -hz + 2, hx - 1, hz - 3, Math.max(1, high - 1), roof(Roof.ALONG_X)));
		} else {
			masses.add(new Mass(-hx + 1, -hz + 1, hx - 1, hz - 1, high, roof(main)));
		}
		masses.add(new Mass(-2, hz - 4, 2, hz, 1, roof(Roof.ALONG_Z)));
		return masses;
	}

	/** Buttresses all the way along both sides. */
	private void sides(int height) {
		buttresses(hx, height, 0);
		if (hx <= 10) for (int z = 4; z <= hz - 2; z += 4) buttresses(hx, height, z, -z);
	}

	private void hearth(int x, int z, Side in) { HumanHouse.chimney(d, look, x, z, in); }

	private boolean hasChimney() { return !isDry() && look.culture() != Culture.ELF && look.culture() != Culture.GOBLIN; }

	void tavern() {
		boolean large = hx > 10;
		raise(Frame.publicStyle(look), body(7, storeys, look.pick(51, 2) == 0 ? Roof.ALONG_X : Roof.ALONG_Z));
		door();
		sides(3);
		int x0 = -hx + 2, x1 = hx - 2, z0 = large ? -hz + 3 : -hz + 2, z1 = large ? hz - 4 : hz - 2;
		// The wings have one floor less, so the steps are in the middle.
		int up = large ? 6 : x1, back = -hz + 2, front = large ? hz - 2 : z1;
		stairs(up, back, storeys);
		Room room = new Room(x0, z0, x1, z1, 0);
		// Barrels at the wall, and the bar in front of them with a way behind it at one end.
		for (int z = z0; z <= z1 - 2; z += 2) d.set(x0, 1, z, Brick.of(Stuff.BARREL, Side.EAST));
		for (int z = z0 + 1; z <= z1 - 2; z += 2) if (d.isSolid(x0 - 1, 2, z)) d.set(x0, 1, z, Brick.of(Stuff.STILL));
		int bar = x0 + 2;
		if (large) {
			for (int z = z0 + 1; z <= z1 - 1; z++) d.set(bar, 1, z, z % 3 == 0 ? Brick.of(Stuff.TIMBER, Side.UP) : Brick.of(Stuff.PLANKS, Shape.SHELF));
			for (int z = z0 + 1; z <= z1 - 1; z += 2) d.set(bar + 1, 1, z, Stuff.PLANKS, Shape.FENCE, Side.SOUTH).set(bar + 1, 2, z, Brick.of(Stuff.CLOTH, Shape.CARPET));
			for (int x = -7; x <= 7; x += 14) for (int z = -hz + 4; z <= hz - 3; z += 4) if (d.isFree(x, 1, z)) post(x, z);
			for (int x : new int[] {-7, 4, 8}) for (int z : new int[] {-1, 3}) if (x + 2 < x1) Rooms.board(d, x, x + 2, z - (x == 8 ? 1 : 0), 0);
			if (hasChimney()) hearth(hx, -2, Side.WEST);
		} else {
			Rooms.board(d, 2, x1 - 1, 1, 0);
			Rooms.line(d, room, List.of(Rooms.TABLE, Rooms.CHAIR, Rooms.one(Stuff.POT)), room.width() + room.depth() + 1, 1, clear(up, back));
		}
		stage(z0);
		Rooms.light(d, room, 3, lamp());
		for (int storey = 1; storey < storeys; storey++) chambers(storey * STOREY, -up, back, up, front, List.of(GUEST, Rooms.SLEEPING));
		// A sign over the street.
		d.set(3, 4, hz, Brick.of(Stuff.TIMBER, Side.SOUTH));
		if (d.isFree(3, 3, hz)) d.set(3, 3, hz, Brick.of(lamp(), Side.UP));
		ornaments();
	}

	private void post(int x, int z) {
		for (int y = 1; y <= 3; y++) d.set(x, y, z, Brick.of(Stuff.BEAM, Side.UP));
	}

	/** Bright cloth where the singers stand, and hangings behind them. */
	private void stage(int north) {
		int stage = -hz + 2;
		for (int x = -2; x <= 2; x++) for (int z = stage; z <= stage + 1; z++) if (d.isSolid(x, 0, z)) d.set(x, 0, z, Math.abs(x) == 2 || z > stage ? Stuff.COLORS : Stuff.CLOTH);
		for (int x = -2; x <= 2; x++) if (x != 0) banner(x, 3, north, Side.SOUTH);
		for (int side = -1; side <= 1; side += 2) if (d.isFree(side * 3, 1, stage) && d.isFree(side * 3, 2, stage) && hx > 10) d.set(side * 3, 1, stage, Stuff.POT);
	}

	void library() {
		boolean large = hx > 10;
		raise(Frame.stoneStyle(look), body(6, storeys, Roof.HIP));
		door();
		sides(5);
		int x0 = -hx + 2, x1 = hx - 2, z0 = large ? -hz + 3 : -hz + 2, z1 = large ? hz - 4 : hz - 2;
		// The wings have one floor less, so the steps are in the middle.
		int up = large ? 5 : x1, back = -hz + 2, front = large ? hz - 2 : z1;
		stairs(up, back, storeys);
		// The shelves that hold real books.
		for (int z = z0; z <= z1; z += 2) d.set(x0, 2, z, Brick.of(Stuff.BOOKCASE, Side.EAST)).set(x0, 1, z, Stuff.PLANKS);
		for (int z = z0 + 1; z <= z1; z += 2) for (int y = 1; y <= 2; y++) d.set(x0, y, z, Stuff.SHELF);
		if (large) {
			// Rows of shelves with ways between them, and tables to read at.
			for (int side = -1; side <= 1; side += 2) {
				for (int row = 6; row <= 10; row += 2) {
					for (int z = z0 + 2; z <= z1 - 1; z++) if (Math.abs(z) > 0 && !(side < 0 && row == 10)) for (int y = 1; y <= 2; y++) if (d.isFree(side * row, y, z)) d.set(side * row, y, z, Stuff.SHELF);
				}
				Rooms.board(d, side * 3, side * 3 + 1, 2, 0);
			}
		} else {
			Rooms.board(d, 2, 4, 2, 0);
		}
		Room room = new Room(x0, z0, x1, z1, 0);
		Rooms.line(d, room, List.of(Rooms.SHELVES, Rooms.one(Stuff.MAPS), Rooms.SHELVES, Rooms.PLANT, Rooms.SHELVES, Rooms.SHELVES), room.width() + 2, 1, clear(up, back));
		for (int storey = 1; storey < storeys; storey++) {
			int y = storey * STOREY;
			gallery(storey, -2, -1, 2, 1);
			Room upstairs = new Room(-up, back, up, front, y);
			List<Rooms.Piece> shelves = new ArrayList<>();
			for (int i = 0; i < room.width() + room.depth(); i++) shelves.add(i % 4 == 3 ? Rooms.TABLE : Rooms.SHELVES);
			Rooms.line(d, upstairs, shelves, room.width() + 1, 1, (x, z) -> z <= back + 1 && x >= up - 5);
			Rooms.light(d, upstairs, 3, lamp());
		}
		if (storeys > 1) chandelier(0, STOREY, 0);
		Rooms.light(d, room, 3, lamp());
		ornaments();
	}

	void market() {
		boolean large = hx > 10;
		raise(Frame.publicStyle(look), body(6, storeys, Roof.HIP));
		door();
		sides(3);
		int x0 = -hx + 2, x1 = hx - 2, z0 = large ? -hz + 3 : -hz + 2, z1 = large ? hz - 4 : hz - 2;
		// The wings have one floor less, so the steps are in the middle.
		int up = large ? 5 : x1, back = -hz + 2, front = large ? hz - 2 : z1;
		stairs(up, back, storeys);
		for (int z = z0; z <= z1 - 1; z += 2) d.set(x0, 1, z, Brick.of(Stuff.BARREL, Side.EAST));
		// Counters under awnings, each with its own goods.
		Stuff[] goods = {Stuff.HAY, Stuff.POT, Stuff.CLOTH, Stuff.PUMPKIN, Stuff.IRON, Stuff.POT};
		int stall = 0;
		for (int x = large ? -9 : 3; x <= x1 - 1; x += 3) {
			if (Math.abs(x) <= 2) continue;
			for (int z : large ? new int[] {-1, 3} : new int[] {1}) {
				d.set(x, 1, z, Stuff.PLANKS, Shape.SHELF, Side.SOUTH);
				d.set(x + 1, 1, z, goods[stall++ % goods.length]);
				d.set(x, 2, z, stall % 2 == 0 ? Stuff.PLANT : Stuff.CANDLE);
				for (int dx = 0; dx <= 1 && large; dx++) d.add(x + dx, 3, z, Brick.of(dx == 0 ? Stuff.CLOTH : Stuff.COLORS));
			}
		}
		Room room = new Room(x0, z0, x1, z1, 0);
		Rooms.line(d, room, List.of(Rooms.LARDER, Rooms.two(Stuff.HAY, Stuff.HAY), Rooms.one(Stuff.POT), Rooms.LARDER, Rooms.one(Stuff.PUMPKIN), Rooms.one(Stuff.CAULDRON)), room.width() + 2, 2, clear(up, back));
		Rooms.light(d, room, 3, lamp());
		for (int storey = 1; storey < storeys; storey++) chambers(storey * STOREY, -up, back, up, front,
			List.of(List.of(Rooms.TABLE, Rooms.CHAIR, Rooms.two(Stuff.IRON, Stuff.GOLD), Rooms.SHELVES, Rooms.one(Stuff.MAPS)), List.of(Rooms.SHELVES, Rooms.one(Stuff.POT), Rooms.TABLE, Rooms.CHAIR, Rooms.one(Stuff.POT))));
		turret();
		ornaments();
	}

	/** A small open tower with a bell on top of the roof. */
	private void turret() {
		int base = storeys * STOREY;
		for (int y = base + 14; y > base; y--) {
			if (d.isFree(0, y, 0)) continue;
			base = y - 1;
			break;
		}
		for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
			d.set(x, base, z, Stuff.PLANKS).set(x, base + 1, z, Stuff.PLANKS);
			boolean corner = x != 0 && z != 0;
			for (int y = 2; y <= 3; y++) d.set(x, base + y, z, corner ? Brick.of(Stuff.PLANKS, Shape.FENCE) : Brick.AIR);
			d.set(x, base + 4, z, Stuff.RIDGE);
		}
		d.set(0, base + 3, 0, Stuff.BELL);
		for (int along = -1; along <= 1; along++) {
			d.set(along, base + 5, -1, Stuff.ROOF, Shape.STAIR, Side.SOUTH).set(along, base + 5, 1, Stuff.ROOF, Shape.STAIR, Side.NORTH);
		}
		d.set(-1, base + 5, 0, Stuff.ROOF, Shape.STAIR, Side.EAST).set(1, base + 5, 0, Stuff.ROOF, Shape.STAIR, Side.WEST);
		d.set(0, base + 5, 0, Stuff.RIDGE).set(0, base + 6, 0, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
	}

	/** A high hall with columns, a table for the council, and offices on a gallery. */
	void guildhall() {
		raise(Frame.stoneStyle(look), body(6, storeys, Roof.ALONG_Z));
		door();
		sides(5);
		boolean large = hx > 10;
		int x0 = -hx + 2, x1 = hx - 2, z0 = large ? -hz + 3 : -hz + 2, z1 = large ? hz - 4 : hz - 2;
		// The wings have one floor less, so the steps are in the middle.
		int up = large ? 5 : x1, back = -hz + 2, front = large ? hz - 2 : z1;
		stairs(up, back, storeys);
		Room room = new Room(x0, z0, x1, z1, 0);
		if (storeys > 1) gallery(1, -2, z0 + 2, 2, hz - 5);
		for (int side = -1; side <= 1; side += 2) for (int z = z0 + 2; z <= z1; z += 4) if (d.isFree(side * 3, 1, z)) column(side * 3, z, 0, STOREY);
		speaker(z0);
		Rooms.line(d, room, List.of(Rooms.BENCH, Rooms.BENCH, Rooms.SHELVES, Rooms.BENCH, Rooms.BENCH, Rooms.one(Stuff.POT), Rooms.SHELVES, Rooms.TABLE, Rooms.BENCH), room.width() + 1, 1, clear(up, back));
		if (storeys > 1) chandelier(0, STOREY, 1);
		Rooms.light(d, room, 3, lamp());
		for (int storey = 1; storey < storeys; storey++) {
			Room upstairs = new Room(-up, back, up, front, storey * STOREY);
			Rooms.line(d, upstairs, List.of(Rooms.TABLE, Rooms.CHAIR, Rooms.SHELVES, Rooms.one(Stuff.MAPS), Rooms.SHELVES, Rooms.CHAIR, Rooms.TABLE, Rooms.PLANT, Rooms.SHELVES, Rooms.one(Stuff.POT)), room.width() + 1, 2, (x, z) -> z <= back + 1 && x >= up - 5);
			Rooms.light(d, upstairs, 3, lamp());
		}
		ornaments();
	}

	/** A lectern on bright cloth in front of whoever comes in, with banners behind it. */
	private void speaker(int north) {
		int z = -hz + 2;
		for (int x = -1; x <= 1; x++) for (int at = z; at <= z + 1; at++) if (d.isSolid(x, 0, at)) d.set(x, 0, at, Stuff.COLORS);
		d.set(0, 1, z, Brick.of(Stuff.LECTERN, Side.SOUTH));
		for (int side = -1; side <= 1; side += 2) banner(side * 2, 3, north, Side.SOUTH);
	}

	/** One long room under a great roof, with tables down both sides. */
	void meadHall() {
		int high = Math.max(1, storeys);
		Frame.Style style = look.culture() == Culture.HUMAN && !isDry() ? new Frame.Style(Stuff.BASE, Stuff.PLANKS, Stuff.PLANKS, Stuff.BEAM, Stuff.BEAM, Stuff.GLASS, true, false, 1, false) : Frame.publicStyle(look);
		List<Mass> masses = new ArrayList<>(List.of(new Mass(-hx + 1, -hz + 1, hx - 1, hz - 1, high, roof(Roof.ALONG_Z)), new Mass(-2, hz - 3, 2, hz, 1, roof(Roof.ALONG_Z))));
		if (hz > 8) masses.add(new Mass(-hx, -2, hx, 2, 1, roof(Roof.ALONG_X)));
		raise(style, masses);
		door();
		if (hz <= 8) buttresses(hx, 3, 0);
		int x1 = hx - 2, z0 = -hz + 2, z1 = hz - 2;
		if (high > 1) open(1, -x1, z0, x1, z1);
		for (int z = z0 + 3; z <= z1 - 1; z += 4) {
			for (int side = -1; side <= 1; side += 2) {
				for (int y = 1; y < high * STOREY; y++) d.set(side * x1, y, z, Brick.of(Stuff.BEAM, Side.UP));
				d.set(side * (x1 - 1), high * STOREY - 1, z, Stuff.PLANKS, Shape.ARCH, side < 0 ? Side.WEST : Side.EAST);
			}
			if (high > 1) for (int x = -x1 + 1; x < x1; x++) d.set(x, STOREY + 2, z, Brick.of(Stuff.TIMBER, Side.EAST));
		}
		for (int side = -1; side <= 1; side += 2) {
			for (int z = z0 + 3; z <= z1 - 2; z++) {
				if (Math.floorMod(z - z0, 6) == 1) continue;
				d.add(side * 3, 1, z, Brick.of(Stuff.PLANKS, Shape.SHELF));
				if (Math.floorMod(z, 3) == 0) d.add(side * 3, 2, z, Brick.of(z % 2 == 0 ? Stuff.CAKE : Stuff.CANDLE));
				d.add(side * 2, 1, z, Brick.of(Stuff.PLANKS, Shape.STAIR, side < 0 ? Side.EAST : Side.WEST));
			}
		}
		// The middle stays free.
		for (int side = -1; side <= 1; side += 2) for (int z = -1; z <= 1; z++) for (int x = 2; x <= 3; x++) for (int y = 1; y <= 2; y++) d.set(side * x, y, z, Stuff.AIR);
		speaker(z0);
		for (int side = -1; side <= 1; side += 2) {
			d.set(side * 3, 1, z0, Stuff.TRIM, Shape.STAIR, Side.NORTH);
			d.add(side * x1, 1, z0, Brick.of(Stuff.BARREL));
			for (int z = z0 + 5; z < z1; z += 4) banner(side * x1, 3, z, side < 0 ? Side.EAST : Side.WEST);
		}
		for (int z = z0 + 3; z <= z1; z += 8) chandelier(0, high > 1 ? 4 : 3, z);
		if (hasChimney()) for (int z = z0 + 5; hz > 8 && z < -3; z += 8) hearth(-hx, z, Side.EAST);
		ornaments();
	}

	/** A castle of the lord of the place, with a throne where the hall of others has its lectern. */
	void keep() {
		boolean large = hx > 10;
		int body = large ? hx - 4 : hx - 1, tower = large ? 6 : 2;
		List<Mass> masses = new ArrayList<>();
		masses.add(new Mass(-body, -hz + (large ? 3 : 1), body, hz - (large ? 5 : 1), storeys, Roof.FLAT));
		for (int side = -1; side <= 1; side += 2) {
			for (int end = -1; end <= 1; end += 2) {
				int x = side * (hx - tower), z = end * (hz - tower);
				masses.add(new Mass(Math.min(side * hx, x), Math.min(end * hz, z), Math.max(side * hx, x), Math.max(end * hz, z), storeys + 1, large && look.pick(52, 2) == 0 && look.culture() != Culture.DWARF ? roof(Roof.HIP) : Roof.FLAT));
			}
		}
		masses.add(new Mass(large ? -4 : -2, hz - (large ? 7 : 3), large ? 4 : 2, hz, large ? 2 : 1, Roof.FLAT));
		raise(Frame.stoneStyle(look), masses);
		door();
		buttresses(hx, 3, 0);
		if (large) for (int x = body + 1; x < hx; x++) for (int side = -1; side <= 1; side += 2) buttress(side * x, 0, side > 0 ? Side.EAST : Side.WEST, 5 + hx - x);
		int x1 = body - 1, z0 = -hz + (large ? 4 : 2), z1 = hz - (large ? 6 : 2);
		stairs(x1, z0, storeys);
		Rooms.flight(d, x1, (storeys - 1) * STOREY, z0, Side.WEST, STOREY, steps());
		int half = large ? 4 : 2;
		if (storeys > 1) gallery(1, -half, large ? z0 + 2 : -1, half, large ? z1 - 2 : 1);
		if (large) {
			for (int side = -1; side <= 1; side += 2) for (int z = z0 + 3; z <= z1; z += 4) if (d.isFree(side * 5, 1, z)) column(side * 5, z, 0, STOREY);
			for (int z = z0 + 2; z <= hz - 1; z++) for (int x = -1; x <= 1; x++) d.set(x, 0, z, x == 0 ? Stuff.CLOTH : Stuff.COLORS);
			throne(z0);
			for (int side = -1; side <= 1; side += 2) Rooms.board(d, side < 0 ? -9 : 7, side < 0 ? -7 : 9, 2, 0);
		}
		speaker(z0);
		Room room = new Room(-x1, z0, x1, z1, 0);
		Rooms.line(d, room, List.of(Rooms.BENCH, Rooms.one(Stuff.POT), Rooms.SHELVES, Rooms.two(Stuff.IRON, Stuff.SKULL), Rooms.one(Stuff.SMITHING), Rooms.BENCH, Rooms.LARDER, Rooms.one(Stuff.CAULDRON), Rooms.one(Stuff.GRINDSTONE), Rooms.BENCH), room.width() + 1, 2, clear(x1, z0));
		Rooms.light(d, room, 3, lamp());
		if (large) for (int z = -4; z <= 4; z += 8) chandelier(0, 4, z);
		for (int storey = 1; storey < storeys; storey++) {
			if (storey == 1 && large) {
				Room upstairs = new Room(-x1, z0, x1, z1, STOREY);
				Rooms.line(d, upstairs, List.of(Rooms.SHELVES, Rooms.TABLE, Rooms.CHAIR, Rooms.one(Stuff.FLETCHING), Rooms.one(Stuff.MAPS), Rooms.SHELVES, Rooms.BENCH, Rooms.one(Stuff.POT)), room.width() + 1, 3, (x, z) -> z <= z0 + 1 && x >= x1 - 5);
				Rooms.light(d, upstairs, 3, lamp());
			} else if (storey > 1 || !large) {
				chambers(storey * STOREY, -x1, z0, x1, z1, List.of(Rooms.SLEEPING, List.of(Rooms.BED, Rooms.TABLE, Rooms.CHAIR, Rooms.SHELVES, Rooms.PLANT)));
			}
		}
		for (int side = -1; side <= 1; side += 2) for (int storey = 1; storey < storeys; storey++) banner(side * (large ? 5 : 3), storey * STOREY + 3, hz - (large ? 4 : 0), Side.SOUTH);
		ornaments();
	}

	private void throne(int north) {
		for (int side = -1; side <= 1; side += 2) {
			d.set(side * 3, 1, north, Stuff.GOLD);
			d.set(side * 3, 2, north, lamp());
			d.set(side * 2, 1, north, Stuff.TRIM, Shape.STAIR, Side.NORTH);
		}
		d.set(0, 1, north, Brick.of(Stuff.CARVED));
		d.set(0, 2, north, Stuff.GOLD);
	}
}
