package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.fortress.Side;

/**
 * What a battle or a beast leaves on the land. All of it lies on the ground as it is: y 0 is the grass, and what is drawn
 * there takes its place. {@code way} chooses between a few ways to draw the same thing.
 */
public final class Memorial {
	/** What a beast walks on. */
	public enum Gait { PAWS, FEET, SOLES, TALONS, COILS }

	private Memorial() {}

	private static Brick lying(Side side) { return Brick.of(Stuff.BONE, side); }

	private static Brick skull() { return Brick.of(Stuff.SKULL, Side.UP); }

	private static Brick slab(Stuff stuff) { return Brick.of(stuff, Shape.SLAB); }

	private static void disc(Drawing d, double radius, int y, Stuff stuff) {
		int reach = (int) radius;
		for (int x = -reach; x <= reach; x++) for (int z = -reach; z <= reach; z++) if (Math.hypot(x, z) <= radius + 0.2) d.set(x, y, z, stuff);
	}

	// --- The dead ----------------------------------------------------------------------------------------------------

	/** The grave of someone who was buried with care, the way their people do it. The stone is at the north end. */
	public static Drawing grave(Look look, int way, boolean old) {
		Drawing d = new Drawing();
		switch (look.culture()) {
			case ELF -> {
				// Elves plant a tree on each, and in time a grove stands there.
				d.set(0, 0, 0, Stuff.OVERGROWN).set(0, 0, -1, Stuff.OVERGROWN).set(0, 0, 1, Stuff.OVERGROWN);
				int tall = old ? 3 + way % 3 : 2;
				for (int y = 1; y <= tall; y++) d.set(0, y, -1, Stuff.BEAM, Side.UP);
				for (int x = -1; x <= 1; x++) for (int z = -2; z <= 0; z++) for (int y = tall; y <= tall + 1; y++) {
					if ((x == 0 || z == -1) && !(x == 0 && z == -1 && y == tall)) d.set(x, y, z, (x + z + y + way) % 4 == 0 ? Stuff.BLOSSOM : Stuff.LEAVES);
				}
				d.set(0, 1, 1, way % 2 == 0 ? Stuff.FLOWER : Stuff.CANDLE);
			}
			case DWARF -> {
				for (int z = -1; z <= 1; z++) d.set(0, 0, z, Stuff.TRIM);
				d.set(0, 1, -1, Stuff.CARVED).set(0, 1, 0, slab(Stuff.TRIM));
				if (!old || way % 3 != 0) d.set(0, 1, 1, slab(Stuff.TRIM));
				if (way % 4 == 0) d.set(0, 2, -1, Stuff.LANTERN, Side.DOWN);
				else if (way % 4 == 1) d.set(0, 2, -1, slab(Stuff.STONE));
			}
			case GOBLIN -> {
				d.set(0, 0, -1, Stuff.BASE).set(0, 0, 0, Stuff.RUBBLE);
				d.set(0, 1, -1, Brick.of(Stuff.TRIM, Shape.FENCE));
				if (way % 2 == 0) d.set(0, 2, -1, Brick.of(Stuff.TRIM, Shape.FENCE));
				d.set(0, way % 2 == 0 ? 3 : 2, -1, skull());
			}
			default -> {
				d.set(0, 0, 0, old ? Stuff.TURF : Stuff.EARTH).set(0, 0, 1, old ? Stuff.TURF : Stuff.EARTH);
				switch (way % 5) {
					case 0 -> d.set(0, 1, -1, Brick.of(Stuff.STONE, Shape.WALL)).set(0, 2, -1, slab(Stuff.STONE));
					case 1 -> d.set(0, 1, -1, old ? Stuff.OVERGROWN : Stuff.CARVED);
					case 2 -> d.set(0, 1, -1, Stuff.STONE, Shape.STAIR, Side.NORTH);
					// Those who could not pay for a stone got two pieces of wood.
					case 3 -> d.set(0, 1, -1, Brick.of(Stuff.PLANKS, Shape.FENCE)).set(0, 2, -1, Brick.of(Stuff.PLANKS, Shape.FENCE));
					default -> d.set(0, 1, -1, Brick.of(old ? Stuff.OVERGROWN : Stuff.STONE));
				}
				if (way % 3 != 0) d.set(0, 1, 1, way % 2 == 0 ? Stuff.FLOWER : Stuff.GRASS);
			}
		}
		return d.finish();
	}

	/** Someone whom nobody buried. */
	public static Drawing remains(int way) {
		Drawing d = new Drawing();
		boolean along = way % 2 == 0;
		d.set(0, 1, 0, skull());
		d.set(0, 0, 0, Stuff.RUBBLE).set(along ? 0 : 1, 0, along ? 1 : 0, lying(along ? Side.SOUTH : Side.EAST));
		if (way % 3 != 0) d.set(along ? 0 : 2, 0, along ? 2 : 0, lying(along ? Side.SOUTH : Side.EAST));
		// A spear that broke off in the ground.
		if (way % 4 == 1) d.set(along ? 1 : 1, 1, along ? 1 : 1, Brick.of(Stuff.PLANKS, Shape.FENCE));
		if (way % 4 == 3) d.set(-1, 1, 0, Brick.of(Stuff.PLANKS, Shape.BOARD, Side.EAST));
		return d.finish();
	}

	/** What is left where a player has laid someone to rest: stones, and a flower. */
	public static Drawing cairn() { return new Drawing().set(0, 0, 0, Stuff.BASE).set(0, 1, 0, Brick.of(Stuff.BASE, Shape.SLAB)); }

	/** A body that was put on a stake for everyone to see. */
	public static Drawing impaled(int way) {
		Drawing d = new Drawing();
		int tall = 2 + way % 2;
		d.set(0, 0, 0, Stuff.RUBBLE);
		for (int y = 1; y <= tall; y++) d.set(0, y, 0, Brick.of(Stuff.PLANKS, Shape.FENCE));
		return d.set(0, tall + 1, 0, skull()).finish();
	}

	/** A dead tree with as many ropes as people were hung on it, five at most. The first hangs in the south, and the others follow against the clock. */
	public static Drawing hangingTree(int hung) {
		Drawing d = new Drawing();
		for (int y = 0; y <= 8; y++) d.set(0, y, 0, Stuff.TIMBER, Side.UP);
		int[][] ways = HANGING;
		for (int i = 0; i < ways.length; i++) {
			int dx = Integer.signum(ways[i][0]), dz = Integer.signum(ways[i][1]), y = 6 + i % 2;
			for (int out = 1; out <= 3; out++) d.set(dx * out, y, dz * out, Stuff.TIMBER, dx == 0 ? Side.SOUTH : Side.EAST);
			d.set(dx * 4, y + 1, dz * 4, Stuff.TIMBER, Side.UP);
			if (i >= hung) continue;
			for (int down = 1; down <= 2; down++) d.set(dx * 3, y - down, dz * 3, Stuff.CHAIN, Side.UP);
			d.set(dx * 3, y - 3, dz * 3, lying(Side.UP)).set(dx * 3, y - 4, dz * 3, lying(Side.UP));
		}
		for (Side root : new Side[] {Side.NORTH, Side.SOUTH, Side.EAST, Side.WEST}) d.set(root.dx(), 1, root.dz(), Brick.of(Stuff.PLANKS, Shape.STAIR, root.opposite()));
		return d.finish();
	}

	/** Where those on a {@link #hangingTree} hang, from its trunk. */
	public static final int[][] HANGING = {{0, 3}, {3, 0}, {0, -3}, {-3, 0}};

	/** Bodies thrown on one heap. */
	public static Drawing heap(Look look, int size) {
		Drawing d = new Drawing();
		double radius = 1.5 + Math.min(2.5, size * 0.12);
		int reach = (int) Math.ceil(radius);
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				double out = Math.hypot(x, z);
				if (out > radius) continue;
				int top = (int) Math.round((radius - out) * 0.9), luck = look.pick(x * 31 + z * 17, 6);
				d.set(x, 0, z, Stuff.RUBBLE);
				for (int y = 1; y <= top; y++) d.set(x, y, z, luck < 4 ? lying(luck % 2 == 0 ? Side.EAST : Side.SOUTH) : Brick.of(Stuff.RUBBLE));
				if (luck == 1 || luck == 5 || x == 0 && z == 0) d.set(x, Math.max(0, top) + 1, z, skull());
			}
		}
		return d.finish();
	}

	/** A long, low hill over those whose names nobody wrote down. It grows with their number. */
	public static Drawing mound(Look look, int dead) {
		Drawing d = new Drawing();
		int half = 2 + Math.min(5, dead / 45), wide = dead > 120 ? 3 : 2, high = dead > 200 ? 3 : dead > 40 ? 2 : 1;
		for (int z = -half; z <= half; z++) {
			for (int x = -wide; x <= wide; x++) {
				double out = Math.hypot((double) x / (wide + 0.4), (double) z / (half + 0.4));
				int top = out > 1 ? 0 : (int) Math.round(high * Math.sqrt(1 - out * out));
				for (int y = 0; y < top; y++) d.set(x, y, z, Stuff.EARTH);
				if (top > 0) d.set(x, top, z, Stuff.TURF);
				else if (out <= 1.25) d.set(x, 1, z, slab(Stuff.BASE));
			}
		}
		// A stone at each end.
		for (int end = -1; end <= 1; end += 2) d.set(0, 1, end * (half + 1), Stuff.TRIM).set(0, 2, end * (half + 1), end < 0 ? Brick.of(Stuff.CARVED) : slab(Stuff.TRIM));
		return d.finish();
	}

	// --- Those who won -----------------------------------------------------------------------------------------------

	/** What the victors put up in the middle of the field. {@code size} is from 0 to 2. */
	public static Drawing monument(Look look, int size, boolean old) {
		Drawing d = new Drawing();
		int tall = 5 + 2 * size;
		switch (look.culture()) {
			case HUMAN -> {
				for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) d.set(x, 0, z, Stuff.BASE).set(x, 1, z, slab(Stuff.TRIM));
				for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) d.set(x, 1, z, Stuff.STONE);
				for (Side side : new Side[] {Side.NORTH, Side.SOUTH, Side.EAST, Side.WEST}) d.set(side.dx(), 2, side.dz(), Stuff.TRIM, Shape.STAIR, side.opposite());
				for (int y = 2; y <= tall; y++) d.set(0, y, 0, y == 3 ? Brick.of(Stuff.CARVED) : old && look.pick(y, 3) == 0 ? Brick.of(Stuff.OVERGROWN) : Brick.of(Stuff.STONE));
				for (int side = -1; side <= 1; side += 2) d.set(side, 4, 0, Brick.of(Stuff.STONE, Shape.WALL)).set(side, 3, 0, Brick.of(Stuff.STONE, Shape.WALL));
				d.set(0, tall + 1, 0, Brick.of(Stuff.TRIM, Shape.WALL)).set(0, tall + 2, 0, old ? slab(Stuff.TRIM) : Brick.of(Stuff.LANTERN, Side.DOWN));
				d.set(0, 5, 1, Stuff.BANNER, Side.SOUTH);
				for (int x = -2; x <= 2; x += 4) for (int z = -2; z <= 2; z += 4) d.set(x, 1, z, Stuff.TRIM).set(x, 2, z, Stuff.CANDLE);
			}
			case DWARF -> {
				for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) d.set(x, 0, z, Stuff.BASE).set(x, 1, z, Math.abs(x) == 2 && Math.abs(z) == 2 ? Brick.of(Stuff.CARVED) : Math.abs(x) == 2 || Math.abs(z) == 2 ? slab(Stuff.TRIM) : Brick.of(Stuff.STONE));
				for (int y = 2; y <= tall; y++) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
					boolean corner = x != 0 && z != 0;
					if (corner && y > tall - 2) continue;
					d.set(x, y, z, y == 3 && !corner ? Stuff.CARVED : corner ? Stuff.TRIM : y % 3 == 0 ? Stuff.TRIM : Stuff.STONE);
				}
				d.set(0, tall + 1, 0, Stuff.ANVIL, Side.SOUTH);
				for (int x = -2; x <= 2; x += 4) for (int z = -2; z <= 2; z += 4) d.set(x, 2, z, Stuff.LANTERN, Side.DOWN);
			}
			case ELF -> {
				disc(d, 3, 0, Stuff.OVERGROWN);
				for (int i = 0; i < 8; i++) {
					int x = (int) Math.round(3 * Math.cos(i * Math.PI / 4)), z = (int) Math.round(3 * Math.sin(i * Math.PI / 4));
					for (int y = 1; y <= 1 + (i + look.pick(5, 3)) % 3; y++) d.set(x, y, z, Stuff.STONE);
				}
				for (int y = 0; y <= tall; y++) d.set(0, y, 0, Stuff.BEAM, Side.UP);
				for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = tall - 1; y <= tall + 3; y++) {
					double out = Math.hypot(Math.hypot(x, z), (y - tall) * 1.3);
					if (out < 3.2 && !(x == 0 && z == 0 && y <= tall)) d.set(x, y, z, look.pick(x * 7 + y * 31 + z * 131, 5) == 0 ? Stuff.BLOSSOM : Stuff.LEAVES);
				}
				d.hang(2, tall - 3, 0, Stuff.LANTERN);
				d.hang(-2, tall - 3, 1, Stuff.LANTERN);
				d.set(0, 1, 2, Stuff.CARVED);
			}
			case GOBLIN -> {
				for (int y = 0; y <= tall; y++) {
					double radius = 2.6 * (1 - (double) y / (tall + 1));
					for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
						if (Math.hypot(x, z) <= radius) d.set(x, y, z, look.pick(x * 7 + y * 31 + z * 131, 3) == 0 ? Brick.of(Stuff.BONE, Side.UP) : Brick.of(Stuff.BASE));
					}
				}
				// Heads all round, looking out.
				for (Side side : new Side[] {Side.NORTH, Side.SOUTH, Side.EAST, Side.WEST}) {
					for (int y = 1; y <= tall - 1; y++) {
						int out = 0;
						while (d.isSolid(side.dx() * out, y, side.dz() * out)) out++;
						if ((y + side.ordinal()) % 2 == 0 || y == 2) d.add(side.dx() * out, y, side.dz() * out, Brick.of(Stuff.SKULL, side));
					}
				}
				d.set(0, tall + 1, 0, Brick.of(Stuff.TRIM, Shape.FENCE)).set(0, tall + 2, 0, skull());
				for (int x = -3; x <= 3; x += 6) d.set(x, 0, 0, Stuff.BASE).set(x, 1, 0, Stuff.SOUL_FIRE);
			}
		}
		return d.finish();
	}

	/** A battle standard, or what is left of one. */
	public static Drawing standard(boolean broken) {
		Drawing d = new Drawing();
		d.set(0, 0, 0, Stuff.RUBBLE);
		for (int y = 1; y <= (broken ? 1 : 4); y++) d.set(0, y, 0, Brick.of(Stuff.PLANKS, Shape.FENCE));
		if (broken) d.set(1, 1, 0, Brick.of(Stuff.COLORS, Shape.CARPET)).set(2, 1, 0, Brick.of(Stuff.PLANKS, Shape.BOARD, Side.EAST));
		else d.set(0, 4, 1, Stuff.BANNER, Side.SOUTH);
		return d.finish();
	}

	// --- What the armies left ----------------------------------------------------------------------------------------

	/** Five blocks of the line that the defenders dug: a bank with stakes, and a ditch in front of it. */
	public static Drawing palisade(int way, boolean broken) {
		Drawing d = new Drawing();
		for (int x = -2; x <= 2; x++) {
			int luck = Math.floorMod(way * 7 + x * 5, 6);
			d.set(x, 1, 0, Stuff.TURF).set(x, 0, 2, Stuff.AIR).set(x, -1, 2, Stuff.RUBBLE).set(x, 0, 1, Stuff.EARTH);
			int tall = broken ? luck < 2 ? 0 : luck < 4 ? 1 : 2 : luck == 0 ? 1 : 2 + luck % 2;
			if (broken && luck == 0) d.set(x, 1, 0, Stuff.AIR);
			else for (int y = 2; y < 2 + tall; y++) d.set(x, y, 0, Stuff.TIMBER, Side.UP);
		}
		return d.finish();
	}

	/** Where soldiers cooked, long cold. */
	public static Drawing hearth() {
		Drawing d = new Drawing();
		d.set(0, 0, 0, Stuff.SCORCHED);
		for (Side side : new Side[] {Side.NORTH, Side.SOUTH, Side.EAST}) d.set(side.dx(), 1, side.dz(), slab(Stuff.BASE));
		d.set(-2, 1, 0, Stuff.BEAM, Side.SOUTH).set(-2, 1, 1, Stuff.BEAM, Side.SOUTH);
		return d.finish();
	}

	/** A cart that lost a wheel. */
	public static Drawing cart() {
		Drawing d = new Drawing();
		for (int z = -2; z <= 2; z++) for (int x = -1; x <= 1; x++) d.set(x, z > 0 ? 1 : 2, z, Brick.of(Stuff.PLANKS, z > 0 ? Shape.SHELF : Shape.SLAB));
		for (int z = -1; z <= 0; z++) d.set(-1, 3, z, Brick.of(Stuff.PLANKS, Shape.SHUTTER, Side.EAST));
		d.set(1, 1, -1, Stuff.TIMBER, Side.EAST).set(-1, 1, -1, Stuff.TIMBER, Side.EAST).set(3, 1, 1, Brick.of(Stuff.PLANKS, Shape.BOARD, Side.EAST));
		d.set(0, 3, -2, Stuff.BARREL, Side.EAST).set(0, 1, 4, Brick.of(Stuff.PLANKS, Shape.FENCE)).set(0, 1, 3, Brick.of(Stuff.PLANKS, Shape.FENCE));
		return d.finish();
	}

	/** A stone thrower that was burned where it stood, with its arm on the ground. */
	public static Drawing engine() {
		Drawing d = new Drawing();
		for (int side = -2; side <= 2; side += 4) {
			for (int z = -3; z <= 3; z++) d.set(side, 1, z, Stuff.TIMBER, Side.SOUTH);
			for (int y = 2; y <= (side < 0 ? 5 : 3); y++) d.set(side, y, 0, Stuff.BEAM, Side.UP);
			d.set(side, 2, -1, Stuff.PLANKS, Shape.STAIR, Side.SOUTH).set(side, 2, 1, Stuff.PLANKS, Shape.STAIR, Side.NORTH);
		}
		for (int x = -1; x <= 1; x++) d.set(x, 1, -3, Stuff.TIMBER, Side.EAST).set(x, 1, 3, Stuff.TIMBER, Side.EAST);
		d.set(-1, 5, 0, Stuff.BEAM, Side.EAST).set(0, 5, 0, Stuff.SCORCHED);
		for (int z = 1; z <= 6; z++) d.set(0, z < 4 ? 2 : 1, z, Stuff.BEAM, Side.SOUTH);
		d.set(0, 2, 6, Brick.of(Stuff.PLANKS, Shape.FENCE)).set(0, 1, 7, Stuff.BASE);
		d.set(3, 1, 2, Stuff.BASE).set(4, 1, 2, Stuff.BASE).set(3, 1, 3, Stuff.BASE).set(3, 2, 2, Stuff.BASE);
		return d.finish();
	}

	/** Stones around the spot where two met alone, with a cairn for the one who lost. */
	public static Drawing duel() {
		Drawing d = new Drawing();
		for (int i = 0; i < 8; i++) {
			int x = (int) Math.round(3 * Math.cos(i * Math.PI / 4)), z = (int) Math.round(3 * Math.sin(i * Math.PI / 4));
			d.set(x, 1, z, i % 2 == 0 ? Brick.of(Stuff.BASE) : slab(Stuff.BASE));
		}
		disc(d, 2, 0, Stuff.RUBBLE);
		return d.set(0, 1, 0, Brick.of(Stuff.BASE, Shape.WALL)).set(0, 2, 0, skull()).finish();
	}

	// --- Beasts ------------------------------------------------------------------------------------------------------

	/** One step of a beast, pressed into the ground. It walks to the north. */
	public static Drawing print(Gait gait, boolean left, boolean burnt) {
		Drawing d = new Drawing();
		Stuff floor = burnt ? Stuff.SCORCHED : Stuff.RUBBLE;
		int[][] shape = switch (gait) {
			case PAWS -> new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {1, 1}, {-1, 1}, {-2, -2}, {0, -2}, {0, -3}, {2, -2}, {-2, -1}, {0, -1}, {2, -1}};
			case FEET -> new int[][] {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {1, 1}, {0, 2}, {1, 2}, {-1, -1}, {0, -1}, {1, -1}, {-1, -2}, {1, -2}, {0, -2}, {left ? 2 : -2, -1}};
			case SOLES -> new int[][] {{-1, -2}, {0, -2}, {1, -2}, {-1, -1}, {0, -1}, {1, -1}, {-1, 0}, {0, 0}, {1, 0}, {-1, 2}, {0, 2}, {1, 2}, {-1, 1}, {0, 1}, {1, 1}};
			case TALONS -> new int[][] {{0, 0}, {0, 1}, {0, 2}, {0, -1}, {0, -2}, {0, -3}, {-1, -1}, {-2, -2}, {-3, -3}, {1, -1}, {2, -2}, {3, -3}};
			case COILS -> new int[][] {{-2, -3}, {-1, -3}, {-1, -2}, {0, -2}, {0, -1}, {1, -1}, {0, 0}, {1, 0}, {0, 1}, {-1, 1}, {-1, 2}, {-2, 2}, {-2, 3}, {-1, 3}, {-3, -3}, {-3, 3}, {0, 2}, {0, -3}};
		};
		for (int[] at : shape) d.set(at[0], 0, at[1], Stuff.AIR).set(at[0], -1, at[1], floor);
		return d.finish();
	}

	/** A tree that burned or was broken off, and never grew again. */
	public static Drawing stump(int way, boolean burnt) {
		Drawing d = new Drawing();
		int tall = 2 + way % 4;
		for (int y = 1; y <= tall; y++) d.set(0, y, 0, burnt && y > 1 ? Brick.of(Stuff.SCORCHED, Side.UP) : Brick.of(Stuff.TIMBER, Side.UP));
		if (!burnt) for (int out = 1; out <= 4; out++) d.set(out + 1, 1, way % 3 - 1, Stuff.TIMBER, Side.EAST);
		else if (way % 2 == 0) d.set(1, tall - 1, 0, Brick.of(Stuff.PLANKS, Shape.FENCE));
		return d.finish();
	}

	/** A boulder that something very strong threw, in the hole it made. */
	public static Drawing boulder(int way) {
		Drawing d = new Drawing();
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
			double out = Math.hypot(x, z);
			if (out > 2.3) continue;
			d.set(x, 0, z, out > 1.5 ? Stuff.AIR : Stuff.BASE).set(x, -1, z, Stuff.RUBBLE);
			if (out <= 1.5 && Math.floorMod(x * 3 + z * 5 + way, 7) != 0) d.set(x, 1, z, Stuff.BASE);
			if (out <= 1) d.set(x, 2, z, x == 0 && z == 0 ? Brick.of(Stuff.BASE) : slab(Stuff.BASE));
		}
		return d.finish();
	}

	/** The bones of a beast with its head in the north, up to 21 blocks long. {@code size} is from 1 to 3. */
	public static Drawing skeleton(int size, boolean winged, int heads) {
		Drawing d = new Drawing();
		int ribs = 2 + size, high = 2 + size;
		for (int z = -ribs; z <= ribs + 4 + size; z++) {
			// The spine comes down to the tip of the tail.
			int y = z <= ribs ? high + 1 : Math.max(1, high + 1 - (z - ribs));
			d.set(0, y, z, lying(Side.SOUTH));
			if (z <= ribs && Math.floorMod(z + ribs, 2) == 0) {
				for (int side = -1; side <= 1; side += 2) {
					boolean gone = z == 0 && side > 0;
					d.set(side, high + 1, z, lying(Side.EAST)).set(side * 2, high, z, lying(Side.UP));
					for (int down = high - 1; down >= 1; down--) if (!gone) d.set(side * (down > 1 ? 3 : 2), down, z, lying(Side.UP));
				}
			}
		}
		for (int head = 0; head < heads; head++) {
			int aside = heads == 1 ? 0 : (head * 2 - heads + 1) * 2, end = -ribs - 3 - size;
			for (int z = -ribs - 1; z >= end; z--) {
				int step = -ribs - z, x = (int) Math.round((double) aside * step / (3 + size));
				d.set(x, Math.max(1, high + 1 - step / 2), z, lying(Side.SOUTH));
			}
			int y = Math.max(1, high + 1 - (3 + size) / 2);
			for (int x = -1; x <= 1; x++) for (int z = end - 3; z < end; z++) d.set(aside + x, y, z, lying(Side.SOUTH));
			for (int side = -1; side <= 1; side += 2) d.set(aside + side, y + 1, end - 1, lying(Side.UP)).set(aside + side, y + 1, end - 2, Stuff.AIR).set(aside + side, y, end - 4, lying(Side.SOUTH));
			d.set(aside, y + 1, end - 1, lying(Side.SOUTH));
		}
		if (winged) {
			for (int side = -1; side <= 1; side += 2) {
				for (int out = 3; out <= 5 + size * 2; out++) d.set(side * out, Math.max(1, high + 2 - Math.abs(out - 5)), -ribs + 1, lying(Side.EAST));
				for (int finger = 0; finger < 3; finger++) for (int back = 1; back <= 3 + size; back++) d.set(side * (5 + finger * 2), 1, -ribs + 1 + back, lying(Side.SOUTH));
			}
		}
		return d.finish();
	}

	/** A colossus that fell: its head, half a face, one arm and a leg, of a metal that turned green. */
	public static Drawing brokenColossus() {
		Drawing d = new Drawing();
		// The chest, on its back and half sunk into the ground.
		for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) for (int y = 0; y <= 2; y++) if (Math.abs(x) < 3 || y < 2 && Math.abs(z) < 3) d.set(x, y, z, Stuff.BRONZE);
		d.set(1, 2, 0, Stuff.AIR).set(1, 2, 1, Stuff.AIR).set(2, 2, 0, Stuff.AIR).set(1, 1, 0, Stuff.AIR);
		// The head rolled away and lies on its side.
		for (int x = 0; x <= 3; x++) for (int z = -9; z <= -6; z++) for (int y = 0; y <= 3; y++) d.set(x, y, z, Stuff.BRONZE);
		d.set(0, 2, -8, Stuff.AIR).set(0, 1, -8, Stuff.AIR).set(0, 2, -7, Stuff.AIR);
		// An arm that still reaches up, and a leg.
		for (int y = 1; y <= 6; y++) d.set(-6, y, -1, Stuff.BRONZE).set(-6, y, 0, Stuff.BRONZE).set(-5, y, -1, Stuff.BRONZE).set(-5, y, 0, Stuff.BRONZE);
		d.set(-6, 7, -1, Stuff.BRONZE).set(-5, 7, 0, Stuff.BRONZE).set(-6, 8, -1, Stuff.BRONZE);
		for (int z = 5; z <= 11; z++) for (int y = 0; y <= 1; y++) d.set(1, y, z, Stuff.BRONZE).set(2, y, z, Stuff.BRONZE);
		for (int y = 0; y <= 3; y++) d.set(1, y, 12, Stuff.BRONZE).set(2, y, 12, Stuff.BRONZE);
		return d.finish();
	}
}
