package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayList;
import java.util.List;

/**
 * Puts furniture along the walls of rooms, so that the middle stays free to walk through. Nothing stands in front of a
 * door, a window keeps its light, and every piece shows its front to the room.
 */
final class Rooms {
	/** One piece of furniture. */
	@FunctionalInterface
	interface Piece {
		/**
		 * @param in the way into the room, with the wall behind
		 * @return false if it does not fit here
		 */
		boolean place(Drawing d, int x, int y, int z, Side in);
	}

	/** The inside of a room, without its walls. y is the floor. */
	record Room(int x0, int z0, int x1, int z1, int y) {
		int width() { return x1 - x0 + 1; }
		int depth() { return z1 - z0 + 1; }
	}

	private Rooms() {}

	static Piece one(Stuff stuff) {
		return (d, x, y, z, in) -> {
			d.set(x, y + 1, z, Brick.of(stuff, in));
			return true;
		};
	}

	/** One on top of the other. It needs a wall behind it, not a window. */
	static Piece two(Stuff low, Stuff high) {
		return (d, x, y, z, in) -> {
			if (!d.isFree(x, y + 2, z) || !d.isSolid(x - in.dx(), y + 2, z - in.dz())) return false;
			d.set(x, y + 1, z, Brick.of(low, in));
			d.set(x, y + 2, z, Brick.of(high, in));
			return true;
		};
	}

	static final Piece SHELVES = (d, x, y, z, in) -> {
		if (!d.isSolid(x - in.dx(), y + 2, z - in.dz()) || !d.isFree(x, y + 3, z)) return false;
		for (int up = 1; up <= 3; up++) d.set(x, y + up, z, Brick.of(Stuff.SHELF, in));
		return true;
	};

	/** Its head is at the wall. */
	static final Piece BED = (d, x, y, z, in) -> {
		int fx = x + in.dx(), fz = z + in.dz();
		if (!d.isFree(fx, y + 1, fz) || !d.isFree(fx + in.dx(), y + 1, fz + in.dz()) || !d.isSolid(fx, y, fz)) return false;
		d.set(fx, y + 1, fz, Brick.of(Stuff.BED, in.opposite()));
		return true;
	};

	/** A board on the wall with a plant or a candle on it, over a chest of drawers. */
	static final Piece DRESSER = (d, x, y, z, in) -> {
		d.set(x, y + 1, z, Brick.of(Stuff.PLANKS, Shape.ARCH, in.opposite()));
		if (d.isFree(x, y + 2, z)) d.set(x, y + 2, z, Stuff.CANDLE);
		return true;
	};

	static final Piece TABLE = (d, x, y, z, in) -> {
		d.set(x, y + 1, z, Brick.of(Stuff.PLANKS, Shape.SHELF));
		d.set(x, y + 2, z, Stuff.CANDLE);
		return true;
	};

	static final Piece CHAIR = (d, x, y, z, in) -> {
		d.set(x, y + 1, z, Stuff.PLANKS, Shape.STAIR, in.opposite());
		return true;
	};

	static final Piece PLANT = (d, x, y, z, in) -> {
		d.set(x, y + 1, z, Stuff.PLANT);
		return true;
	};

	static final Piece BENCH = (d, x, y, z, in) -> {
		d.set(x, y + 1, z, Stuff.PLANKS, Shape.STAIR, in.opposite());
		return true;
	};

	/** Goods on a shelf over a barrel. */
	static final Piece LARDER = (d, x, y, z, in) -> {
		if (!d.isSolid(x - in.dx(), y + 3, z - in.dz()) || !d.isFree(x, y + 3, z)) return one(Stuff.POT).place(d, x, y, z, in);
		d.set(x, y + 1, z, Stuff.POT);
		d.set(x, y + 2, z, Stuff.PLANKS, Shape.LID, in.opposite());
		d.set(x, y + 3, z, Stuff.PLANT);
		return true;
	};

	/** What stands in the workshop of each trade. The first is what the work is done at. */
	static List<Piece> workshop(Kind kind) {
		return switch (kind) {
			case SMITHY -> List.of(one(Stuff.ANVIL), one(Stuff.FORGE), one(Stuff.CAULDRON), one(Stuff.GRINDSTONE), one(Stuff.SMITHING), two(Stuff.IRON, Stuff.LANTERN), one(Stuff.POT));
			case CARPENTRY -> List.of(one(Stuff.TABLE), one(Stuff.FLETCHING), two(Stuff.TIMBER, Stuff.TIMBER), one(Stuff.TIMBER), CHAIR, two(Stuff.PLANKS, Stuff.PLANKS));
			case WEAVERY -> List.of(one(Stuff.LOOM), two(Stuff.CLOTH, Stuff.CLOTH), one(Stuff.LOOM), one(Stuff.CLOTH), CHAIR, two(Stuff.COLORS, Stuff.CLOTH));
			case FISHERY -> List.of(one(Stuff.TABLE), one(Stuff.POT), one(Stuff.CAULDRON), LARDER, one(Stuff.SMOKER), one(Stuff.POT));
			case MASONRY -> List.of(one(Stuff.SAW), two(Stuff.STONE, Stuff.CARVED), one(Stuff.TRIM), one(Stuff.BASE), one(Stuff.CAULDRON), two(Stuff.TRIM, Stuff.TRIM));
			case KITCHEN -> List.of(one(Stuff.SMOKER), one(Stuff.FURNACE), LARDER, one(Stuff.CAULDRON), TABLE, LARDER, one(Stuff.POT));
			case FARM -> List.of(one(Stuff.COMPOST), two(Stuff.HAY, Stuff.HAY), one(Stuff.HAY), LARDER, one(Stuff.PUMPKIN), one(Stuff.CAULDRON));
			case TANNERY -> List.of(one(Stuff.CAULDRON), one(Stuff.CAULDRON), one(Stuff.CLOTH), one(Stuff.TABLE), TABLE, one(Stuff.POT));
			case STUDY -> List.of(one(Stuff.TABLE), SHELVES, SHELVES, TABLE, CHAIR, SHELVES);
			case MAP_ROOM -> List.of(one(Stuff.MAPS), SHELVES, TABLE, CHAIR, one(Stuff.POT), one(Stuff.POT));
			case HEALER -> List.of(one(Stuff.STILL), one(Stuff.CAULDRON), LARDER, SHELVES, PLANT, TABLE);
			default -> List.of(one(Stuff.TABLE), CHAIR, TABLE, CHAIR, LARDER, SHELVES, one(Stuff.POT));
		};
	}

	static final List<Piece> LIVING = List.of(CHAIR, TABLE, CHAIR, LARDER, DRESSER, one(Stuff.POT));
	static final List<Piece> COOKING = List.of(one(Stuff.FURNACE), one(Stuff.CAULDRON), LARDER);
	static final List<Piece> SLEEPING = List.of(BED, DRESSER, BED, PLANT, one(Stuff.POT), SHELVES, CHAIR);

	/**
	 * Puts these along the walls, spread evenly.
	 *
	 * @param kept  true for places that have to stay free
	 * @param every how many places along the wall each piece gets
	 */
	static void line(Drawing d, Room room, List<Piece> pieces, int start, int every, Kept kept) {
		List<int[]> slots = slots(room);
		int next = 0;
		for (int i = 0; i < slots.size() && next < pieces.size(); i++) {
			int[] slot = slots.get(Math.floorMod(start + i, slots.size()));
			if (i % every != 0) continue;
			Side in = Side.values()[slot[2]];
			if (kept.keeps(slot[0], slot[1]) || !fits(d, room, slot[0], slot[1], in)) continue;
			if (pieces.get(next).place(d, slot[0], room.y(), slot[1], in)) next++;
		}
		// What found no place in the first round may stand closer to the rest.
		if (every > 1 && next < pieces.size()) line(d, room, pieces.subList(next, pieces.size()), start + 1, 1, kept);
	}

	@FunctionalInterface
	interface Kept { boolean keeps(int x, int z); }

	/** Every place at a wall, clockwise from the north-west corner. */
	private static List<int[]> slots(Room r) {
		List<int[]> slots = new ArrayList<>();
		for (int x = r.x0(); x <= r.x1(); x++) slots.add(new int[] {x, r.z0(), Side.SOUTH.ordinal()});
		for (int z = r.z0() + 1; z <= r.z1(); z++) slots.add(new int[] {r.x1(), z, Side.WEST.ordinal()});
		for (int x = r.x1() - 1; x >= r.x0(); x--) slots.add(new int[] {x, r.z1(), Side.NORTH.ordinal()});
		for (int z = r.z1() - 1; z > r.z0(); z--) slots.add(new int[] {r.x0(), z, Side.EAST.ordinal()});
		return slots;
	}

	private static boolean fits(Drawing d, Room room, int x, int z, Side in) {
		if (!d.isFree(x, room.y() + 1, z) || !d.isSolid(x, room.y(), z)) return false;
		Brick wall = d.get(x - in.dx(), room.y() + 1, z - in.dz());
		if (wall == null || !wall.isSolid()) return false;
		// Nothing right beside a door either, so that two can pass.
		for (Side side : new Side[] {Side.NORTH, Side.EAST, Side.SOUTH, Side.WEST}) {
			Brick beside = d.get(x + side.dx(), room.y() + 1, z + side.dz());
			if (beside != null && beside.shape() == Shape.DOOR) return false;
		}
		return true;
	}

	/** Lamps from the ceiling, close enough together that nothing can hide in the dark. */
	static void light(Drawing d, Room room, int height, Stuff lamp) {
		int alongX = Math.max(1, Math.round(room.width() / 8f)), alongZ = Math.max(1, Math.round(room.depth() / 8f));
		for (int i = 0; i < alongX; i++) {
			for (int j = 0; j < alongZ; j++) {
				d.hang(room.x0() + (2 * i + 1) * room.width() / (2 * alongX), room.y() + height, room.z0() + (2 * j + 1) * room.depth() / (2 * alongZ), lamp);
			}
		}
	}

	/** A rug let into the floor, with a border. */
	static void rug(Drawing d, int x0, int z0, int x1, int z1, int y) {
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				boolean edge = x == x0 || x == x1 || z == z0 || z == z1;
				if (d.isSolid(x, y, z)) d.set(x, y, z, edge ? Stuff.COLORS : Stuff.CLOTH);
			}
		}
	}

	/** A table with a bench on both sides, along x. */
	static void board(Drawing d, int x0, int x1, int z, int y) {
		for (int x = x0; x <= x1; x++) {
			d.set(x, y + 1, z, Brick.of(Stuff.PLANKS, Shape.SHELF));
			d.set(x, y + 1, z - 1, Stuff.PLANKS, Shape.STAIR, Side.NORTH);
			d.set(x, y + 1, z + 1, Stuff.PLANKS, Shape.STAIR, Side.SOUTH);
			if ((x - x0) % 2 == 1) d.set(x, y + 2, z, (x - x0) % 4 == 1 ? Stuff.CANDLE : Stuff.CAKE);
		}
	}

	/**
	 * A straight flight of steps to the next floor.
	 *
	 * @param up where it rises to
	 */
	static void flight(Drawing d, int x, int y, int z, Side up, int rise, Stuff stuff) {
		// Whoever climbs the flight below needs all the room there is.
		boolean above = d.get(x, y - rise + 1, z) != null && d.get(x, y - rise + 1, z).shape() == Shape.STAIR;
		boolean cornered = !d.isFree(x - up.dx(), y + 1, z - up.dz());
		for (int i = 0; i < rise; i++) {
			int sx = x + up.dx() * i, sz = z + up.dz() * i;
			for (int clear = y + i + 2; clear <= y + rise; clear++) d.set(sx, clear, sz, Stuff.AIR);
			// In a corner the first step is taken from the side.
			d.set(sx, y + i + 1, sz, stuff, Shape.STAIR, i == 0 && cornered ? Side.NORTH : up);
			if (i > 0 && !above) d.set(sx, y + i, sz, stuff, Shape.ARCH, up.opposite());
		}
		if (cornered && !d.isFree(x, y + 1, z + 1)) d.set(x, y + 1, z + 1, Stuff.AIR);
	}
}
