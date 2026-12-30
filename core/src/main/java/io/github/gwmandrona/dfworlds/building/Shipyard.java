package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.ship.ShipKind;

/**
 * Draws ships. The bow points south, and the middle of the hull is at x 0 and z 0. The deck is y 0, and everything below
 * it is under water. Air is drawn inside the hull, where the sea must not show.
 */
public final class Shipyard {
	private static final Side[] SIDES = {Side.EAST, Side.WEST, Side.SOUTH, Side.NORTH};

	private final Drawing d = new Drawing();
	private final ShipKind kind;
	private final int stern, bow;

	private Shipyard(ShipKind kind) {
		this.kind = kind;
		stern = -kind.length / 2;
		bow = stern + kind.length - 1;
	}

	public static Drawing draw(ShipKind kind) {
		Shipyard yard = new Shipyard(kind);
		yard.hull();
		switch (kind) {
			case CUTTER -> yard.cutter();
			case COG -> yard.cog();
			case CARRACK -> yard.carrack();
		}
		return yard.d.finish();
	}

	/** Half the width of the hull here, or -1 where there is none. */
	private int width(int y, int z) {
		if (z < stern || z > bow || y < -kind.draft) return -1;
		double along = (z - stern) / (double) (kind.length - 1);
		// Full from the stern to well past the middle, then round to a point. Lower down, the bow lies further back.
		double lean = Math.max(0, -y) * 0.02;
		double plan = along < 0.12 ? 0.72 + along * 2.3 : along < 0.58 - lean ? 1 : Math.sqrt(Math.max(0, 1 - Math.pow((along - 0.58 + lean) / (0.42 - lean * 0.4), 2)));
		double deep = -y / (kind.draft + 0.6);
		double round = y >= 0 ? 1 : Math.sqrt(1 - deep * deep);
		double half = (kind.half + 0.3) * plan * round;
		return half < 0.25 ? -1 : (int) Math.round(half);
	}

	private boolean inside(int x, int y, int z) { return y <= 0 && Math.abs(x) <= width(y, z); }

	private boolean isRim(int x, int z) {
		for (Side side : SIDES) if (!inside(x + side.dx(), 0, z + side.dz())) return true;
		return false;
	}

	private void hull() {
		for (int z = stern; z <= bow; z++) {
			for (int y = -kind.draft; y <= 0; y++) {
				for (int x = -kind.half; x <= kind.half; x++) {
					if (!inside(x, y, z)) continue;
					Side in = null;
					for (Side side : SIDES) if (in == null && !inside(x + side.dx(), y, z + side.dz())) in = side.opposite();
					boolean floor = !inside(x, y - 1, z);
					if (y == 0 && in == null) d.set(x, y, z, Stuff.FLOOR);
					else if (floor && in != null && y < 0) d.set(x, y, z, Stuff.PLANKS, Shape.ARCH, in);
					// A dark band along the waterline.
					else if (y == 0) d.set(x, y, z, Brick.of(Stuff.BEAM, in.dx() == 0 ? Side.EAST : Side.SOUTH));
					else if (floor || in != null) d.set(x, y, z, Stuff.PLANKS);
					else d.set(x, y, z, Stuff.AIR);
				}
			}
			if (kind != ShipKind.CUTTER && inside(0, -kind.draft, z)) d.set(0, -kind.draft, z, Brick.of(Stuff.TIMBER, Side.SOUTH));
		}
		// The side above the deck, with a gap on both sides to step ashore.
		int gap = gangway();
		for (int z = stern; z <= bow; z++) {
			for (int x = -kind.half; x <= kind.half; x++) {
				if (!inside(x, 0, z) || !isRim(x, z)) continue;
				if (z >= gap && z <= gap + 1 && Math.abs(x) == width(0, z)) continue;
				int post = Math.floorMod(z, 4), high = z > bow - kind.length / 6 ? 2 : 1;
				for (int y = 1; y <= high; y++) d.set(x, y, z, post == 0 ? Brick.of(Stuff.TIMBER, Side.UP) : Brick.of(Stuff.PLANKS));
				if (kind != ShipKind.CUTTER && z <= bow - 1) d.set(x, high + 1, z, high == 2 ? Brick.of(Stuff.PLANKS, Shape.SLAB) : Brick.of(Stuff.PLANKS, Shape.FENCE));
			}
		}
	}

	private int gangway() { return kind == ShipKind.CUTTER ? -2 : 2; }

	/** Drawn where the deck ends on both sides, so that ships can lie beside a quay. */
	public static int beam(ShipKind kind) { return kind.half; }

	private void mast(int z, int foot, int top) {
		for (int y = foot; y <= top; y++) d.set(0, y, z, Brick.of(Stuff.TIMBER, Side.UP));
	}

	/** A square sail that bellies out to the front, below its yard. */
	private void sail(int z, int low, int high, int half) {
		int middle = low + (high - low) / 2;
		for (int x = -half - 1; x <= half + 1; x++) if (x != 0) d.set(x, high + 1, z, Brick.of(Stuff.TIMBER, Side.EAST));
		for (int y = low; y <= high; y++) {
			double hang = (high + 0.5 - y) / (high - low + 1);
			for (int x = -half; x <= half; x++) {
				double belly = Math.sin(hang * Math.PI) * (1 - Math.pow(x / (half + 1.0), 2)) * Math.min(2.2, half * 0.45);
				boolean dyed = switch (kind) {
					case CUTTER -> Math.floorMod(y - low, 3) == 1;
					case COG -> Math.floorMod(x + half, 4) >= 2;
					case CARRACK -> half > 3 && (x == 0 || y == middle || y == middle + 1 && x == 0);
				};
				d.set(x, y, z + 1 + (int) Math.round(belly), dyed ? Stuff.CLOTH : Stuff.COLORS);
			}
		}
	}

	private void pennant(int z, int y) {
		d.set(0, y, z, Brick.of(Stuff.PLANKS, Shape.FENCE));
		for (int back = 1; back <= 3; back++) d.set(0, y + (back == 2 ? 1 : 0), z - back, Brick.of(Stuff.CLOTH));
	}

	/** A long wooden spike before the bow. */
	private void bowsprit(int y, int length) {
		for (int i = 0; i <= length; i++) d.set(0, y + i / 3, bow + i, Brick.of(Stuff.TIMBER, Side.SOUTH));
		d.set(0, y + length / 3 - 1, bow + length, Brick.of(Stuff.LANTERN, Side.UP));
	}

	private void barrel(int x, int y, int z) { d.set(x, y, z, Stuff.BARREL); }

	/** A hatch with a ladder down into the hold, behind the mast that holds it. */
	private void hatch(int mast) {
		for (int y = -kind.draft + 1; y <= 0; y++) d.set(0, y, mast - 1, Brick.of(Stuff.LADDER, Side.NORTH));
	}

	private void cutter() {
		mast(1, -kind.draft + 1, 10);
		sail(1, 3, 8, 3);
		pennant(1, 11);
		bowsprit(1, 3);
		// A deck low enough to sit on the side.
		barrel(-1, 1, 4);
		barrel(1, 1, 4);
		d.set(0, 1, stern + 2, Brick.of(Stuff.HELM, Side.SOUTH));
		d.set(0, 1, stern, Brick.of(Stuff.PLANKS));
		d.set(0, 2, stern, Stuff.LANTERN);
		d.set(-1, 1, -3, Stuff.PLANKS, Shape.STAIR, Side.WEST);
		d.set(1, 1, -4, Stuff.PLANKS, Shape.STAIR, Side.EAST);
	}

	/**
	 * A cabin with a deck on its roof. Its walls follow the side of the ship.
	 *
	 * @param from  the end nearer the stern
	 * @param floor the deck it stands on
	 * @param front the side of its door
	 */
	private void castle(int from, int to, int floor, Side front) {
		int door = front == Side.SOUTH ? to : from, roof = floor + 4;
		for (int z = from; z <= to; z++) {
			int half = width(0, z);
			for (int x = -half; x <= half; x++) {
				boolean side = Math.abs(x) == half || z == from || z == to || Math.abs(x) > width(0, z + 1) || Math.abs(x) > width(0, z - 1);
				boolean corner = Math.abs(x) == half && (z == from || z == to);
				for (int y = floor + 1; y < roof; y++) {
					boolean window = side && !corner && y == floor + 2 && z != door && (Math.abs(x) == half ? Math.floorMod(z - from, 3) == 2 : Math.floorMod(x, 2) == 1);
					d.set(x, y, z, !side ? Brick.AIR : corner ? Brick.of(Stuff.TIMBER, Side.UP) : window ? Brick.of(Stuff.GLASS) : Brick.of(Stuff.PLANKS));
				}
				d.set(x, roof, z, side ? Brick.of(Stuff.BEAM, z == from || z == to ? Side.EAST : Side.SOUTH) : Brick.of(Stuff.FLOOR));
				if (side) d.set(x, roof + 1, z, corner ? Brick.of(Stuff.PLANKS) : Brick.of(Stuff.PLANKS, Shape.FENCE));
				if (corner && z != door) d.set(x, roof + 2, z, Stuff.LANTERN);
			}
		}
		d.set(0, floor + 1, door, Stuff.PLANKS, Shape.DOOR, front);
		d.set(0, floor + 2, door, Stuff.AIR);
		// Steps up to the roof, beside the door.
		int x = -width(0, door) + 1;
		for (int up = 1; up <= 4; up++) {
			int z = door + front.dz() * (5 - up);
			if (up < 4) for (int y = floor + 1; y < floor + up; y++) d.set(x, y, z, Stuff.PLANKS);
			d.set(x, floor + up, z, Stuff.PLANKS, Shape.STAIR, front.opposite());
			for (int y = floor + up + 1; y <= floor + up + 3; y++) if (y > floor + 1) d.set(x, y, z, Stuff.AIR);
		}
		d.set(x, roof + 1, door, Stuff.AIR);
	}

	private void cabin(int from, int floor) {
		int half = width(0, from + 1) - 1;
		d.set(-half, floor + 1, from + 2, Brick.of(Stuff.BED, Side.NORTH));
		barrel(half, floor + 1, from + 1);
		d.set(half, floor + 1, from + 2, Brick.of(Stuff.MAPS));
		d.set(0, floor + 1, from + 1, Brick.of(Stuff.TABLE));
		d.set(0, floor + 2, from + 1, Stuff.CANDLE);
		d.set(0, floor + 3, from + 2, Brick.of(Stuff.LANTERN, Side.UP));
	}

	private void cog() {
		mast(3, -kind.draft + 1, 17);
		hatch(3);
		sail(3, 5, 13, 5);
		nest(3, 15);
		pennant(3, 18);
		castle(stern, stern + 6, 0, Side.SOUTH);
		cabin(stern, 0);
		d.set(0, 5, stern + 4, Brick.of(Stuff.HELM, Side.SOUTH));
		bowsprit(1, 5);
		platform(bow - 4);
		d.set(0, 2, bow - 3, Brick.of(Stuff.BALLISTA, Side.SOUTH));
		for (int z = -7; z <= -4; z++) {
			barrel(-2, -kind.draft + 1, z);
			barrel(2, -kind.draft + 1, z);
		}
		d.hang(0, -1, -3, Stuff.LANTERN);
		d.hang(0, -1, 6, Stuff.LANTERN);
	}

	/** A raised floor in the bow, for a ballista to shoot over the side. */
	private void platform(int from) {
		for (int z = from; z < bow; z++) {
			int half = width(0, z);
			for (int x = -half; x <= half; x++) {
				if (!isRim(x, z)) d.set(x, 1, z, z == from ? Brick.of(Stuff.FLOOR, Shape.STAIR, Side.SOUTH) : Brick.of(Stuff.FLOOR));
				else d.set(x, 1, z, Stuff.PLANKS).set(x, 2, z, z == from ? Brick.of(Stuff.PLANKS, Shape.SLAB) : Brick.of(Stuff.PLANKS, Shape.FENCE));
			}
		}
	}

	private void nest(int z, int y) {
		for (int x = -1; x <= 1; x++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (x == 0 && dz == 0) continue;
				d.set(x, y, z + dz, Stuff.PLANKS);
				d.set(x, y + 1, z + dz, Brick.of(Stuff.PLANKS, Shape.FENCE));
			}
		}
		for (int up = 1; up <= y; up++) d.set(0, up, z - 1, Brick.of(Stuff.LADDER, Side.NORTH));
		d.set(0, y + 1, z - 1, Stuff.AIR);
	}

	private void carrack() {
		castle(stern, stern + 9, 0, Side.SOUTH);
		cabin(stern, 0);
		castle(bow - 9, bow - 4, 0, Side.NORTH);
		d.set(1, 1, bow - 6, Brick.of(Stuff.BED, Side.SOUTH));
		d.set(0, 3, bow - 7, Brick.of(Stuff.LANTERN, Side.UP));
		mast(1, -kind.draft + 1, 24);
		hatch(1);
		sail(1, 6, 14, 6);
		sail(1, 17, 20, 3);
		nest(1, 22);
		pennant(1, 25);
		mast(bow - 8, 1, 19);
		sail(bow - 8, 8, 14, 4);
		pennant(bow - 8, 20);
		mast(stern + 4, 1, 18);
		sail(stern + 4, 9, 14, 4);
		pennant(stern + 4, 19);
		d.set(0, 5, stern + 7, Brick.of(Stuff.HELM, Side.SOUTH));
		bowsprit(2, 7);
		for (int side = -1; side <= 1; side += 2) {
			for (int z : new int[] {-4, 5}) {
				int x = side * (width(0, z) - 1);
				d.set(x, 1, z, Brick.of(Stuff.BALLISTA, side < 0 ? Side.WEST : Side.EAST));
			}
		}
		for (int z = -12; z <= -5; z++) {
			barrel(-3, -kind.draft + 1, z);
			barrel(3, -kind.draft + 1, z);
		}
		for (int z : new int[] {-9, -4, 7, 12}) d.hang(0, -1, z, Stuff.LANTERN);
	}
}
