package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.building.Rooms.Kept;
import io.github.gwmandrona.dfworlds.building.Rooms.Room;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.List;

/** What dwarves cut into a mountain: a great hall on columns, vaulted passages, and rooms for every purpose. */
public final class Depths {
	/** From the middle of the great hall to its walls, and its height. */
	public static final int HALL = 22, HIGH = 14;
	/** Of passages, homes and larger rooms, from floor to ceiling. */
	public static final int PASSAGE = 5, HOME = 5, ROOM = 7, TRADING_HALL = Exchange.HIGH;

	private Depths() {}

	/** One column of a passage. The numbers say how far it is from the middle of the nearest passage each way. */
	public static void passage(Look look, int x, int z, int offX, int offZ, boolean open, boolean ruined, Rampart.Sink sink) {
		int nearest = Math.min(offX, offZ);
		boolean crossing = offX <= 2 && offZ <= 2, pillar = !open && Math.floorMod(x + z, 4) == 0;
		sink.set(x, -1, z, Brick.of(Stuff.BASE));
		sink.set(x, 0, z, Brick.of(!open ? Stuff.BASE : nearest == 0 ? crossing && offX == offZ ? Stuff.CARVED : Stuff.TRIM : Stuff.FLOOR));
		for (int y = 1; y < PASSAGE; y++) {
			Brick brick = open ? Brick.AIR : Brick.of(pillar ? Stuff.TRIM : y == 1 ? Stuff.BASE : look.pick(x * 7 + y * 3 + z * 11, 14) == 0 ? Stuff.OVERGROWN : Stuff.STONE);
			// The ceiling is lower at the walls.
			if (open && y == PASSAGE - 1 && nearest == 1 && Math.max(offX, offZ) > 1) {
				boolean alongZ = offX < offZ;
				int side = alongZ ? Math.floorMod(x, 16) - 8 : Math.floorMod(z, 16) - 8;
				brick = Brick.of(Stuff.STONE, Shape.ARCH, alongZ ? side > 0 ? Side.EAST : Side.WEST : side > 0 ? Side.SOUTH : Side.NORTH);
			}
			sink.set(x, y, z, brick);
		}
		sink.set(x, PASSAGE, z, Brick.of(nearest == 0 && Math.floorMod(x + z, 4) == 0 ? Stuff.TRIM : Stuff.STONE));
		if (open && nearest == 0 && (offX == 0 && offZ == 0 || offX == 8 || offZ == 8) && !ruined) sink.set(x, PASSAGE - 1, z, Brick.of(Stuff.LANTERN, Side.UP));
		// Never in the middle, so that every room can still be reached.
		if (ruined && open && nearest == 1 && Math.floorMod(x, 16) != 0 && Math.floorMod(z, 16) != 0 && look.pick(x * 31 + z * 17, 7) == 0) sink.set(x, 1, z, Brick.of(Stuff.RUBBLE));
	}

	/** The great hall. Its middle is left free for the stair, and so are four ways to the passages around it. */
	public static Drawing greatHall(Look look, boolean ruined) {
		Drawing d = new Drawing();
		Landmark hall = new Landmark(d, look, 2 * HALL + 1, 2 * HALL + 1, 1);
		for (int x = -HALL; x <= HALL; x++) {
			for (int z = -HALL; z <= HALL; z++) {
				int ax = Math.abs(x), az = Math.abs(z), ring = Math.max(ax, az), across = Math.min(ax, az);
				boolean wall = ring == HALL, pilaster = wall && (across % 6 == 3 || across == HALL);
				d.set(x, -1, z, Stuff.BASE);
				d.set(x, 0, z, wall ? Stuff.BASE : ring == 7 || ring == 12 || ring == 20 ? Stuff.TRIM : across == 0 && ring > 7 ? Stuff.CARVED : ring > 12 && ring < 20 && (x + z & 1) == 0 ? Stuff.STONE : Stuff.FLOOR);
				for (int y = 1; y < HIGH; y++) {
					d.set(x, y, z, !wall ? Stuff.AIR : pilaster ? y == 7 ? Stuff.CARVED : Stuff.TRIM : y == 1 ? Stuff.BASE : y == 7 ? Stuff.TRIM : look.pick(x * 7 + y * 3 + z * 11, 14) == 0 ? Stuff.OVERGROWN : Stuff.STONE);
				}
				boolean rib = ax == 9 || az == 9 || ax == 16 || az == 16;
				d.set(x, HIGH, z, rib || wall ? Stuff.TRIM : Stuff.STONE);
				if (rib && !wall && ring > 4) d.set(x, HIGH - 1, z, Stuff.TRIM, Shape.SHELF, Side.SOUTH);
				if (wall && (across <= 2)) {
					// Four high arches.
					for (int y = 1; y <= 6; y++) d.set(x, y, z, across <= 1 && y < PASSAGE - (across == 1 ? 1 : 0) ? Brick.AIR : Brick.of(y == 6 ? Stuff.CARVED : Stuff.TRIM));
					if (across <= 1) d.set(x, 0, z, Stuff.CARVED);
				}
			}
		}
		for (int x : new int[] {-16, -9, 9, 16}) for (int z : new int[] {-16, -9, 9, 16}) pillar(d, x, z);
		if (!ruined) furnish(d, hall, look);
		else fall(d, look);
		return d.finish();
	}

	/** As thick as five blocks, with a wide foot and head. */
	private static void pillar(Drawing d, int cx, int cz) {
		for (int x = -2; x <= 2; x++) {
			for (int z = -2; z <= 2; z++) {
				int far = Math.abs(x) + Math.abs(z), ring = Math.max(Math.abs(x), Math.abs(z));
				for (int y = 1; y < HIGH; y++) {
					if (far <= 1) d.set(cx + x, y, cz + z, y == 4 || y == HIGH - 4 ? Stuff.CARVED : far == 0 ? Stuff.STONE : Stuff.TRIM);
					else if (ring == 1 && (y == 1 || y == HIGH - 1)) d.set(cx + x, y, cz + z, Stuff.TRIM);
				}
				if (ring == 2 && Math.min(Math.abs(x), Math.abs(z)) == 0) d.set(cx + x, HIGH - 1, cz + z, Stuff.TRIM, Shape.ARCH, x > 0 ? Side.WEST : x < 0 ? Side.EAST : z > 0 ? Side.NORTH : Side.SOUTH);
			}
		}
	}

	private static void furnish(Drawing d, Landmark hall, Look look) {
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sz = -1; sz <= 1; sz += 2) {
				for (int at : new int[] {5, 13}) {
					hall.chandelier(sx * at, 7, sz * 13);
					if (at == 13) hall.chandelier(sx * at, 7, sz * 5);
				}
				d.hang(sx * 19, 4, sz * 19, Stuff.LANTERN);
				// Lamps on the columns.
				d.set(sx * 9, 3, sz * 9 - 2 * sz, Stuff.TRIM, Shape.ARCH, sz > 0 ? Side.SOUTH : Side.NORTH);
				d.set(sx * 9, 4, sz * 9 - 2 * sz, Stuff.LANTERN);
				for (int along : new int[] {6, 12}) {
					hall.banner(sx * along, 9, sz * (HALL - 1), sz > 0 ? Side.NORTH : Side.SOUTH);
					hall.banner(sx * (HALL - 1), 9, sz * along, sx > 0 ? Side.WEST : Side.EAST);
				}
				// A row of dwarves in stone.
				statue(d, sx * 5, sz * 20, sz > 0 ? Side.NORTH : Side.SOUTH);
				statue(d, sx * 20, sz * 5, sx > 0 ? Side.WEST : Side.EAST);
			}
		}
		// The great forge in one corner, with a pool of lava that lights it.
		for (int x = 17; x <= 21; x++) for (int z = -21; z <= -17; z++) {
			boolean rim = x == 17 || z == -17;
			d.set(x, 0, z, Stuff.BASE).set(x, -1, z, Stuff.BASE);
			if (!rim) d.set(x, 0, z, x == 21 || z == -21 ? Stuff.BASE : Stuff.LAVA);
			else d.set(x, 1, z, Stuff.TRIM, Shape.WALL, Side.SOUTH);
		}
		for (int i = 0; i < 4; i++) {
			d.set(11 + i, 1, -21, new Stuff[] {Stuff.FORGE, Stuff.ANVIL, Stuff.SMITHING, Stuff.CAULDRON}[i], Side.SOUTH);
			d.set(21, 1, -14 + i, new Stuff[] {Stuff.FORGE, Stuff.IRON, Stuff.GRINDSTONE, Stuff.FORGE}[i], Side.WEST);
		}
		// Mushrooms grow in another.
		for (int x = -21; x <= -17; x++) for (int z = -21; z <= -17; z++) d.set(x, 0, z, Stuff.MUD);
		for (int[] at : new int[][] {{-19, -19, 5}, {-20, -13, 0}, {-13, -20, 0}}) {
			if (at[2] == 0) {
				d.set(at[0], 1, at[1], Stuff.POT);
				continue;
			}
			for (int y = 1; y < at[2]; y++) d.set(at[0], y, at[1], Stuff.STEM);
			for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) d.set(at[0] + x, Math.max(Math.abs(x), Math.abs(z)) == 2 ? at[2] - 1 : at[2], at[1] + z, Math.abs(x * z) == 4 ? Stuff.AIR : Stuff.MUSHROOM);
		}
		// Tables, and water to drink.
		for (int z : new int[] {12, 19}) Rooms.board(d, -14, -11, z, 0);
		for (int x = 17; x <= 20; x++) for (int z = 17; z <= 20; z++) {
			boolean rim = x == 17 || x == 20 || z == 17 || z == 20;
			d.set(x, 0, z, Stuff.BASE).set(x, 1, z, rim ? Stuff.TRIM : Stuff.WATER);
		}
		d.set(12, 1, 20, Stuff.POT).set(13, 1, 20, Stuff.STONE).set(13, 2, 20, Stuff.CANDLE).set(11, 1, 21, Stuff.PLANKS, Shape.STAIR, Side.SOUTH);
	}

	private static void statue(Drawing d, int x, int z, Side front) {
		d.set(x, 1, z, Stuff.TRIM).set(x, 2, z, Stuff.STONE).set(x, 3, z, Stuff.CARVED).set(x, 4, z, Stuff.TRIM, Shape.STAIR, front.opposite());
		d.set(x + front.dx(), 1, z + front.dz(), Stuff.TRIM, Shape.STAIR, front.opposite());
	}

	/** Broken columns and stones from the ceiling, which still holds. */
	private static void fall(Drawing d, Look look) {
		for (int x = -HALL + 1; x < HALL; x++) for (int z = -HALL + 1; z < HALL; z++) {
			int ring = Math.max(Math.abs(x), Math.abs(z)), across = Math.min(Math.abs(x), Math.abs(z));
			if (ring < 5 || across <= 2) continue;
			if (look.pick(600 + Math.round(x / 7f) * 5 + Math.round(z / 7f) * 41, 3) == 0) for (int y = 3 + look.pick(x + z * 3, 4); y < HIGH - 2; y++) if (d.stuff(x, y, z) != Stuff.AIR) d.set(x, y, z, Stuff.AIR);
			if (d.isFree(x, 1, z) && look.pick(x * 31 + z * 17, 9) == 0) d.set(x, 1, z, Stuff.RUBBLE);
		}
	}

	/** One room, with its door in the south wall. */
	public static Drawing room(Look look, int width, int depth, Decay decay) {
		Drawing d = new Drawing();
		if (look.kind() == Kind.TRADING_HALL) {
			new Exchange(d, look).carve(decay);
			return d.set(Exchange.HALF, 2, 0, Stuff.CARVED).finish();
		}
		int hx = width / 2, hz = depth / 2, high = look.kind().isHome() ? HOME : ROOM;
		for (int x = -hx; x <= hx; x++) {
			for (int z = -hz; z <= hz; z++) {
				boolean edgeX = Math.abs(x) == hx, edgeZ = Math.abs(z) == hz, edge = edgeX || edgeZ;
				boolean pillar = edge && (edgeX && edgeZ || Math.floorMod(edgeX ? z : x, 4) == 2);
				d.set(x, -1, z, Stuff.BASE);
				d.set(x, 0, z, edge ? Stuff.BASE : Math.abs(x) == hx - 1 || Math.abs(z) == hz - 1 ? Stuff.TRIM : Stuff.FLOOR);
				for (int y = 1; y < high; y++) d.set(x, y, z, !edge ? Stuff.AIR : pillar ? Stuff.TRIM : y == 1 ? Stuff.BASE : y == high - 2 && high > 5 ? Stuff.CARVED : Stuff.STONE);
				boolean rib = Math.floorMod(x, 4) == 2 || Math.floorMod(z, 4) == 2;
				d.set(x, high, z, edge || rib ? Stuff.TRIM : Stuff.STONE);
				if (!edge && (Math.abs(x) == hx - 1 && Math.floorMod(z, 4) == 2)) d.set(x, high - 1, z, Stuff.TRIM, Shape.ARCH, x > 0 ? Side.EAST : Side.WEST);
			}
		}
		if (decay == Decay.WHOLE || decay == Decay.ROBBED) furnish(d, look, hx, hz, high);
		for (int side = -1; side <= 1; side++) for (int y = 1; y <= 3; y++) d.set(side, y, hz, y == 3 ? Stuff.CARVED : Stuff.TRIM);
		boolean open = decay != Decay.WHOLE && decay != Decay.ROBBED;
		d.set(0, 1, hz, open ? Brick.AIR : Brick.of(Stuff.PLANKS, Shape.DOOR, Side.SOUTH)).set(0, 2, hz, Stuff.AIR);
		if (open) {
			for (int x = -hx; x <= hx; x++) for (int z = -hz; z <= hz; z++) {
				boolean edge = Math.abs(x) == hx || Math.abs(z) == hz;
				// Rock stands behind these walls, so they are marked but never opened.
				for (int y = 1; y < high && edge; y++) if (d.isSolid(x, y, z) && look.pick(x * 7 + y * 3 + z * 11, 5) < 2) d.set(x, y, z, decay == Decay.EMPTY ? Stuff.OVERGROWN : Stuff.SCORCHED);
				if (!edge && x != 0 && Math.max(Math.abs(x), Math.abs(z)) > 1 && look.pick(x * 31 + z * 17, 8) == 0) d.set(x, 1, z, decay == Decay.EMPTY && (x + z & 1) == 0 ? Stuff.COBWEB : Stuff.RUBBLE);
			}
		}
		d.set(hx, 2, 0, Stuff.CARVED);
		return d.finish();
	}

	private static void furnish(Drawing d, Look look, int hx, int hz, int high) {
		Landmark hall = new Landmark(d, look, 2 * hx + 1, 2 * hz + 1, 1);
		Room room = new Room(-hx + 1, -hz + 1, hx - 1, hz - 1, 0);
		Kept middle = (x, z) -> Math.abs(x) <= 1 && z >= -1, wide = (x, z) -> middle.keeps(x, z) || Math.abs(x) <= 2 && z <= -hz + 3;
		int north = -hz + 2, start = room.width() + 1;
		if (look.kind().isHome()) {
			List<Rooms.Piece> work = Rooms.workshop(look.kind());
			work.getFirst().place(d, -hx + 1, 0, hz - 1, Side.EAST);
			Rooms.rug(d, -1, -1, 1, 1, 0);
			Rooms.line(d, room, List.of(Rooms.BED), 0, 1, middle);
			d.set(0, 1, -hz, Stuff.HEARTH, Side.SOUTH);
			Rooms.line(d, room, work.subList(1, work.size()), start, 2, (x, z) -> middle.keeps(x, z) || x == 0);
			Rooms.line(d, room, Rooms.COOKING, 2, 1, (x, z) -> middle.keeps(x, z) || x == 0);
			Rooms.light(d, room, high - 1, Stuff.LANTERN);
			return;
		}
		switch (look.kind()) {
			case TEMPLE, SHRINE -> {
				for (int x = -2; x <= 2; x++) for (int z = north - 1; z <= north + 1; z++) d.set(x, 0, z, Math.abs(x) == 2 || z == north + 1 ? Stuff.CARVED : Stuff.COLORS);
				d.set(0, 1, north, Stuff.ALTAR);
				for (int side = -1; side <= 1; side += 2) {
					d.set(side * 2, 1, north, Stuff.TRIM, Shape.WALL, Side.SOUTH).set(side * 2, 2, north, Stuff.CANDLE);
					hall.banner(side * 2, 4, north - 1, Side.SOUTH);
					for (int z = 2; z < hz - 1; z += 2) for (int x = 2; x < hx - 1; x++) d.set(side * x, 1, z, Stuff.PLANKS, Shape.STAIR, Side.SOUTH);
					if (hx > 4) for (int z = -2; z <= 2; z += 4) if (d.isFree(side * (hx - 2), 1, z)) hall.column(side * (hx - 2), z, 0, high);
				}
			}
			case TAVERN -> {
				for (int z = north; z < hz - 1; z += 2) d.set(-hx + 1, 1, z, Stuff.BARREL, Side.EAST);
				for (int z = north; z < hz - 2; z++) d.set(-hx + 3, 1, z, Stuff.PLANKS, Shape.SHELF, Side.SOUTH);
				for (int x = -2; x <= 2; x++) for (int z = north; z <= north + 1; z++) d.set(x, 0, z, Math.abs(x) == 2 ? Stuff.COLORS : Stuff.CLOTH);
				Rooms.board(d, 3, hx - 2, 2, 0);
				Rooms.line(d, room, List.of(Rooms.one(Stuff.STILL), Rooms.one(Stuff.POT), Rooms.LARDER, Rooms.one(Stuff.CAULDRON)), start, 2, wide);
			}
			case MARKET -> {
				for (int z = north; z < hz - 1; z += 2) d.set(-hx + 1, 1, z, Stuff.BARREL, Side.EAST);
				for (int z = -3; z <= 3; z += 3) d.set(3, 1, z, Stuff.PLANKS, Shape.SHELF, Side.SOUTH).set(4, 1, z, z == 0 ? Stuff.CLOTH : Stuff.IRON).set(3, 2, z, Stuff.CANDLE);
				Rooms.line(d, room, List.of(Rooms.LARDER, Rooms.two(Stuff.HAY, Stuff.PUMPKIN), Rooms.one(Stuff.POT), Rooms.two(Stuff.STONE, Stuff.CARVED), Rooms.one(Stuff.POT)), 1, 2, wide);
			}
			case LIBRARY -> {
				for (int z = north; z < hz - 1; z += 2) d.set(-hx + 1, 1, z, Stuff.STONE).set(-hx + 1, 2, z, Stuff.BOOKCASE, Side.EAST);
				Rooms.board(d, 2, hx - 3, 1, 0);
				Rooms.line(d, room, java.util.Collections.nCopies(14, Rooms.SHELVES), 0, 1, middle);
			}
			case TOMB -> {
				for (int side = -1; side <= 1; side += 2) for (int z = -hz + 2; z < hz - 1; z += 2) {
					d.set(side * (hx - 1), 1, z, Stuff.CARVED).set(side * (hx - 2), 1, z, Stuff.GRAVE).set(side * (hx - 3), 1, z, Stuff.TRIM, Shape.SLAB, Side.SOUTH);
					d.set(side * (hx - 1), 2, z, z % 4 == 0 ? Brick.of(Stuff.SKULL, Side.UP) : Brick.of(Stuff.CANDLE));
				}
				d.set(0, 1, -hz + 1, Stuff.GRAVE).set(0, 2, -hz + 1, Stuff.GOLD);
			}
			default -> {
				for (int x = -1; x <= 1; x++) for (int z = north; z <= hz - 1; z++) d.set(x, 0, z, x == 0 ? Stuff.CLOTH : Stuff.COLORS);
				d.set(0, 1, north, Stuff.LECTERN, Side.SOUTH);
				for (int side = -1; side <= 1; side += 2) {
					hall.banner(side * 2, 4, north - 1, Side.SOUTH);
					for (int z = -3; z <= 3; z += 3) if (z != 0) hall.column(side * 3, z, 0, high);
				}
				Rooms.line(d, room, List.of(Rooms.BENCH, Rooms.BENCH, Rooms.SHELVES, Rooms.two(Stuff.IRON, Stuff.SKULL), Rooms.BENCH, Rooms.one(Stuff.POT), Rooms.one(Stuff.MAPS), Rooms.SHELVES), start, 2, wide);
			}
		}
		if (hx > 4) hall.chandelier(0, 4, 0);
		else d.hang(0, 4, 0, Stuff.LANTERN);
		for (int side = -1; side <= 1; side += 2) for (int end = -1; end <= 1; end += 2) d.hang(side * (hx - 2), 4, end * (hz - 2), Stuff.LANTERN);
	}
}
