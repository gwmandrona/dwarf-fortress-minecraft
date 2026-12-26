package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.fortress.Side;

/** What lies between the houses of a place: fields, gardens, graves and the like. Heights are above the ground of each column. */
public enum Yard {
	FIELD, ORCHARD, GARDEN, GRAVES, WELL, WOODPILE, HAY, TOTEM, GROVE, MUSHROOMS, STONEYARD, SUPPLIES;

	/** From the middle to the edge. */
	public static final int REACH = 5;

	/** What a people keeps between its houses. */
	public static Yard of(Look look) {
		Yard[] ways = switch (look.culture()) {
			case HUMAN -> look.wealth() > 1 ? new Yard[] {GARDEN, WELL, GRAVES, WOODPILE, ORCHARD, FIELD, WELL} : new Yard[] {FIELD, ORCHARD, WELL, HAY, FIELD, GRAVES, GARDEN};
			case DWARF -> new Yard[] {MUSHROOMS, STONEYARD, WELL, GRAVES, FIELD, STONEYARD};
			case ELF -> new Yard[] {GROVE, GARDEN, GROVE, ORCHARD};
			case GOBLIN -> new Yard[] {TOTEM, SUPPLIES, TOTEM, MUSHROOMS, GRAVES};
		};
		return ways[look.pick(400, ways.length)];
	}

	/** @param cared false where nobody is left to do the work */
	public Drawing draw(Look look, boolean cared) {
		Drawing d = new Drawing();
		switch (this) {
			case FIELD -> field(d, look, cared);
			case ORCHARD -> orchard(d, look);
			case GARDEN -> garden(d, look, cared);
			case GRAVES -> graves(d, look, cared);
			case WELL -> well(d, look, cared);
			case WOODPILE -> woodpile(d);
			case HAY -> hay(d);
			case TOTEM -> totem(d, look, cared);
			case GROVE -> grove(d, look);
			case MUSHROOMS -> mushrooms(d, look);
			case STONEYARD -> stoneyard(d, look);
			case SUPPLIES -> supplies(d, look);
		}
		return d.finish();
	}

	private static void fence(Drawing d, Look look, Stuff stuff, Shape shape) {
		int gate = look.pick(401, 2) == 0 ? 0 : 2;
		for (int at = -REACH; at <= REACH; at++) {
			for (int side = -1; side <= 1; side += 2) {
				d.set(at, 1, side * REACH, stuff, side > 0 && at == gate && shape == Shape.FENCE ? Shape.GATE : shape, Side.SOUTH);
				if (Math.abs(at) < REACH) d.set(side * REACH, 1, at, stuff, shape, Side.SOUTH);
			}
		}
		if (shape != Shape.FENCE) d.set(gate, 1, REACH, Stuff.AIR);
	}

	private static void field(Drawing d, Look look, boolean cared) {
		boolean alongX = look.pick(402, 2) == 0;
		for (int x = -REACH + 1; x < REACH; x++) {
			for (int z = -REACH + 1; z < REACH; z++) {
				int row = alongX ? z : x;
				if (row == 0) d.set(x, 0, z, Stuff.PAVING);
				else if (cared) d.set(x, 0, z, Stuff.FARMLAND).set(x, 1, z, Stuff.CROP);
				else if (look.pick(x * 7 + z * 3, 3) == 0) d.set(x, 1, z, Stuff.GRASS);
			}
		}
		fence(d, look, Stuff.PLANKS, Shape.FENCE);
		if (cared) d.set(0, 1, 0, Stuff.PLANKS, Shape.FENCE, Side.SOUTH).set(0, 2, 0, Stuff.HAY).set(0, 3, 0, Stuff.SCARECROW);
	}

	private static void tree(Drawing d, Look look, int x, int z, int height) {
		for (int y = 1; y <= height; y++) d.set(x, y, z, Stuff.BEAM, Side.UP);
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int y = height - 1; y <= height + 2; y++) {
			double out = dx * dx + dz * dz + (y - height - 0.3) * (y - height - 0.3) * 1.3;
			if (out < 4.7 && d.isFree(x + dx, y, z + dz)) d.set(x + dx, y, z + dz, look.pick(x * 5 + dx * 31 + dz * 7 + y, 6) == 0 ? Stuff.BLOSSOM : Stuff.LEAVES);
		}
	}

	private static void orchard(Drawing d, Look look) {
		for (int x = -3; x <= 3; x += 6) for (int z = -3; z <= 3; z += 6) tree(d, look, x, z, 3 + look.pick(x + z + 420, 2));
		d.set(0, 1, 0, Stuff.HAY).set(1, 1, 0, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
	}

	private static void garden(Drawing d, Look look, boolean cared) {
		fence(d, look, Stuff.LEAVES, Shape.FULL);
		for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
			if (x == 0 || z == 0) d.set(x, 0, z, Stuff.PAVING);
			else if (Math.abs(x) < 4 && Math.abs(z) < 4 && look.pick(x * 11 + z * 5, cared ? 2 : 5) == 0) d.set(x, 1, z, (x + z) % 3 == 0 ? Stuff.GRASS : Stuff.FLOWER);
		}
		for (int side = -1; side <= 1; side += 2) d.set(side * 4, 1, 0, Stuff.PLANKS, Shape.STAIR, side < 0 ? Side.WEST : Side.EAST);
		d.set(0, 1, 0, Stuff.TRIM, Shape.WALL, Side.SOUTH).set(0, 2, 0, cared ? Brick.of(Stuff.LANTERN) : Brick.AIR);
	}

	private static void graves(Drawing d, Look look, boolean cared) {
		fence(d, look, Stuff.BASE, Shape.WALL);
		for (int x = -3; x <= 3; x += 2) for (int z = -3; z <= 3; z += 3) {
			int kind = look.pick(x * 3 + z * 17 + 430, 5);
			if (kind == 0) continue;
			d.set(x, 1, z, kind == 1 ? Brick.of(Stuff.STONE, Shape.STAIR, Side.NORTH) : kind == 2 ? Brick.of(Stuff.CARVED) : Brick.of(kind == 3 ? Stuff.BASE : Stuff.TRIM, Shape.WALL));
			d.set(x, 0, z + 1, Stuff.EARTH);
			if (cared && kind > 2) d.set(x, 1, z + 1, Stuff.FLOWER).set(x, 0, z + 1, Stuff.TURF);
		}
		if (cared) d.set(-4, 1, -4, Stuff.TRIM, Shape.WALL, Side.SOUTH).set(-4, 2, -4, Stuff.LANTERN);
	}

	private static void well(Drawing d, Look look, boolean cared) {
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
			int ring = Math.max(Math.abs(x), Math.abs(z));
			d.set(x, 0, z, ring == 2 ? Stuff.PAVING : Stuff.BASE);
			if (ring == 1) d.set(x, 1, z, x != 0 && z != 0 ? Brick.of(Stuff.STONE) : Brick.of(Stuff.STONE, Shape.SLAB));
		}
		d.set(0, 0, 0, cared ? Stuff.WATER : Stuff.EARTH).set(0, -1, 0, Stuff.BASE);
		for (int x = -1; x <= 1; x += 2) for (int y = 2; y <= 3; y++) d.set(x, y, 0, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
		for (int x = -1; x <= 1; x++) {
			d.set(x, 1, 0, x == 0 ? Brick.AIR : Brick.of(Stuff.STONE));
			d.set(x, 4, 0, Stuff.RIDGE).set(x, 4, -1, Stuff.ROOF, Shape.STAIR, Side.SOUTH).set(x, 4, 1, Stuff.ROOF, Shape.STAIR, Side.NORTH);
		}
		d.set(0, 3, 0, Stuff.CHAIN, Side.UP);
		d.set(3, 1, 2, Stuff.PLANKS, Shape.STAIR, Side.EAST);
		if (look.pick(440, 2) == 0) d.set(-3, 1, 1, Stuff.POT);
	}

	private static void woodpile(Drawing d) {
		for (int x = -4; x <= -1; x++) for (int y = 1; y <= 2; y++) for (int z = -2; z <= 0; z++) if (y == 1 || z == -1) d.set(x, y, z, Stuff.BEAM, Side.EAST);
		for (int z = 1; z <= 3; z++) d.set(3, 1, z, Stuff.TIMBER, Side.SOUTH);
		for (int x = 1; x <= 4; x++) for (int z = -4; z <= -2; z++) {
			if ((x == 1 || x == 4) && z != -3) for (int y = 1; y <= 2; y++) d.set(x, y, z, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
			d.set(x, 3, z, Stuff.ROOF, Shape.SLAB, Side.SOUTH);
		}
		d.set(2, 1, -4, Stuff.HAY).set(3, 1, -4, Stuff.TIMBER, Side.EAST).set(0, 1, 3, Stuff.TIMBER, Side.UP);
	}

	private static void hay(Drawing d) {
		for (int side = -1; side <= 1; side += 2) for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 1; y <= 3; y++) {
			if (Math.abs(x) + Math.abs(z) <= 3 - y) d.set(side * 3 + x, y, side * 2 + z, Stuff.HAY, y == 3 ? Side.UP : side > 0 ? Side.EAST : Side.SOUTH);
		}
		for (int x = -2; x <= 0; x++) d.set(x, 1, 3, Stuff.PLANKS, Shape.SHELF, Side.SOUTH);
		d.set(3, 1, -3, Stuff.PUMPKIN).set(4, 1, -3, Stuff.PUMPKIN).set(3, 1, -4, Stuff.HAY);
	}

	private static void totem(Drawing d, Look look, boolean cared) {
		for (int y = 1; y <= 5; y++) d.set(0, y, 0, y == 3 ? Brick.of(Stuff.CARVED) : y == 5 ? Brick.of(Stuff.TRIM, Shape.WALL) : Brick.of(Stuff.BONE, Side.UP));
		d.set(0, 6, 0, Stuff.SKULL, Side.UP);
		for (int side = -1; side <= 1; side += 2) {
			d.set(side, 4, 0, Stuff.BONE, Side.EAST).set(side * 2, 4, 0, Stuff.BONE, Side.EAST).set(side * 2, 5, 0, Stuff.SKULL, Side.UP);
			for (int other = -1; other <= 1; other += 2) {
				int height = 2 + look.pick(side * 2 + other + 450, 3);
				GoblinHouse.spike(d, side * 4, 1, other * 4, height);
				if (look.pick(side + other * 3 + 460, 2) == 0) d.set(side * 4, 1 + height, other * 4, Stuff.SKULL, Side.UP);
				if (cared) d.set(side * 3, 0, other, Stuff.BASE).set(side * 3, 1, other, Stuff.SOUL_FIRE);
			}
		}
	}

	private static void grove(Drawing d, Look look) {
		tree(d, look, -2, -2, 6);
		tree(d, look, 3, 2, 5);
		for (int i = 0; i < 20; i++) {
			double angle = Math.PI * 2 * i / 20;
			int x = (int) Math.round(Math.cos(angle) * 4.4), z = (int) Math.round(Math.sin(angle) * 4.4);
			if (d.isFree(x, 1, z) && i % 5 != 0) d.set(x, 1, z, i % 3 == 0 ? Stuff.GRASS : Stuff.FLOWER);
		}
		d.hang(-1, 3, -1, Stuff.LANTERN);
		d.hang(2, 3, 1, Stuff.LANTERN);
		d.set(0, 1, 1, Stuff.STONE, Shape.SLAB, Side.SOUTH).set(-1, 1, 1, Stuff.STONE, Shape.STAIR, Side.WEST);
	}

	private static void mushrooms(Drawing d, Look look) {
		for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (x * x + z * z < 18) d.set(x, 0, z, Stuff.MUD);
		int[][] spots = {{-2, -2, 5}, {2, 1, 4}, {-2, 3, 3}};
		for (int[] at : spots) {
			for (int y = 1; y < at[2]; y++) d.set(at[0], y, at[1], Stuff.STEM);
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) d.set(at[0] + x, at[2], at[1] + z, Stuff.MUSHROOM);
			if (at[2] > 4) for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) if (Math.max(Math.abs(x), Math.abs(z)) == 2 && Math.abs(x * z) < 4) d.set(at[0] + x, at[2] - 1, at[1] + z, Stuff.MUSHROOM);
		}
		d.set(3, 1, -3, look.pick(470, 2) == 0 ? Stuff.COMPOST : Stuff.POT);
	}

	private static void stoneyard(Drawing d, Look look) {
		for (int x = -4; x <= -2; x++) for (int z = -3; z <= -1; z++) for (int y = 1; y <= 3; y++) if (look.pick(x * 3 + z * 7 + y, 5) > y - 1) if (y == 1 || !d.isFree(x, y - 1, z)) d.set(x, y, z, (x + z & 1) == 0 ? Stuff.BASE : Stuff.STONE);
		// A statue that is not finished yet.
		d.set(2, 1, -2, Stuff.STONE).set(2, 2, -2, Stuff.CARVED).set(2, 3, -2, Stuff.TRIM, Shape.WALL, Side.SOUTH);
		for (int x = 1; x <= 3; x += 2) for (int y = 1; y <= 3; y++) d.set(x, y, -3, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
		d.set(2, 3, -3, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
		d.set(1, 1, 2, Stuff.SAW).set(2, 1, 3, Stuff.TRIM, Shape.SLAB, Side.SOUTH).set(-2, 1, 3, Stuff.STONE, Shape.STAIR, Side.EAST).set(-3, 1, 3, Stuff.TRIM);
	}

	/** What a camp or an army keeps under the open sky. */
	private static void supplies(Drawing d, Look look) {
		d.set(-2, 1, -2, Stuff.TIMBER, Side.EAST).set(-1, 1, -2, Stuff.TIMBER, Side.EAST).set(-2, 2, -2, Stuff.TIMBER, Side.EAST);
		d.set(2, 1, -1, Stuff.HAY).set(2, 1, 0, Stuff.POT).set(3, 1, -1, Stuff.CAULDRON);
		for (int z = 1; z <= 3; z++) d.set(-3, 1, z, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
		d.set(-3, 2, 1, Stuff.SKULL, Side.UP).set(0, 1, 2, Stuff.GRINDSTONE);
		for (int y = 1; y <= 3; y++) d.set(3, y, 3, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
		d.set(3, 4, 3, look.culture() == Culture.GOBLIN ? Brick.of(Stuff.SKULL, Side.UP) : Brick.of(Stuff.LANTERN));
	}
}
