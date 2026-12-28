package io.github.gwmandrona.dfworlds.building;

import java.util.ArrayList;
import java.util.List;

import io.github.gwmandrona.dfworlds.building.Mass.Roof;
import io.github.gwmandrona.dfworlds.building.Rooms.Room;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.trade.Stall;

/**
 * The trading hall of a large town. A high nave runs from the door to the bank at its north end, with three stalls on each
 * side of it. Everything that people use stands at the same place in all of them, whoever built it and also in the rock.
 */
final class Exchange extends Hall {
	/** From the middle to the edge of the plot, and the height of one in the rock. */
	static final int HALF = 14, HIGH = 12;
	/** From the middle of the hall to the counters, to the traders, and to the goods at the wall. */
	private static final int COUNTER = 7, TRADER = 9, BACK = 12;
	/** The counters and the trader's place at each of the three stalls on a side, from the door on. The gap in it is next to the last number. */
	private static final int[][] BAYS = {{5, 9, 7}, {-3, 2, 0}, {-8, -5, -6}};
	private static final int BANK = -10;

	Exchange(Drawing d, Look look) { super(d, look, 2 * HALF + 1, 2 * HALF + 1, 2); }

	/** Where the trader of a stall stands, as x and z. */
	static int[] trader(Stall stall) { return new int[] {side(stall) * TRADER, BAYS[stall.ordinal() / 2][2]}; }

	/** Behind the bars in front of whoever comes in. */
	static int[] banker() { return new int[] {0, BANK - 1}; }

	private static int side(Stall stall) { return stall.ordinal() % 2 == 0 ? -1 : 1; }

	/** One that stands above the ground. */
	void build() {
		Culture culture = look.culture();
		boolean elf = culture == Culture.ELF, goblin = culture == Culture.GOBLIN, dwarf = culture == Culture.DWARF;
		List<Mass> masses = new ArrayList<>();
		masses.add(new Mass(-6, -HALF + 1, 6, HALF - 1, 3, roof(elf || dwarf ? Roof.HIP : Roof.ALONG_Z)));
		// Every pair of stalls has a gable of its own.
		for (int bay = -9; bay <= 9; bay += 9) masses.add(new Mass(-HALF + 1, bay - 4, HALF - 1, bay + 4, 2, dwarf ? Roof.FLAT : roof(elf ? Roof.HIP : Roof.ALONG_X)));
		masses.add(new Mass(-3, HALF - 4, 3, HALF, 1, roof(Roof.ALONG_Z)));
		if (dwarf || goblin) {
			for (int side = -1; side <= 1; side += 2) for (int end = goblin ? 1 : -1; end <= 1; end += 2) {
				int x = side * (HALF - 1), z = end * (HALF - 1), in = x - side * 4, up = z - end * 4;
				masses.add(new Mass(Math.min(x, in), Math.min(z, up), Math.max(x, in), Math.max(z, up), goblin ? 4 : 3, goblin ? Roof.HIP : Roof.FLAT));
			}
		}
		raise(dwarf ? Frame.stoneStyle(look) : Frame.publicStyle(look), masses);
		door();
		buttresses(hx, 5, -4, 0, 4);
		stairs(BACK, -BACK, 2);
		gallery(1, -5, -9, 5, 9);
		open(2, -5, -BACK, 5, BACK);
		if (!isDry() && !dwarf) open(3, -5, -BACK, 5, BACK);
		for (int side = -1; side <= 1; side += 2) for (int z = -4; z <= 4; z += 8) {
			if (elf) tree(side * 6, z);
			else for (int floor = 0; floor <= STOREY; floor += STOREY) column(side * 6, z, floor, STOREY);
		}
		for (int z = -6; z <= 6; z += 6) for (int x = -5; x <= 5; x++) d.set(x, 3 * STOREY, z, Brick.of(goblin || dwarf || isDry() ? Stuff.TRIM : Stuff.TIMBER, Side.EAST));
		inside(3);
		upstairs();
		for (int z = -6; z <= 6; z += 6) chandelier(0, 7, z);
		front();
		if (culture == Culture.HUMAN) turret();
		ornaments();
	}

	/** A living tree that holds the hall, with its crown above the roof. */
	private void tree(int x, int z) {
		int top = 3 * STOREY + 5;
		for (int y = 1; y <= top; y++) d.set(x, y, z, Brick.of(Stuff.BEAM, Side.UP));
		for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) for (int dy = -1; dy <= 3; dy++) {
			int far = dx * dx + dz * dz + 2 * (dy - 1) * (dy - 1);
			if (far > 11 - look.pick(x + dx * 5 + dz * 17 + dy * 3, 4)) continue;
			d.add(x + dx, top + dy, z + dz, Brick.of(look.pick(x + dx * 7 + dz * 3 + dy, 7) == 0 ? Stuff.BLOSSOM : Stuff.LEAVES));
		}
		// Branches below the galleries.
		for (Side side : new Side[] {Side.NORTH, Side.SOUTH}) if (d.isFree(x, 3, z + side.dz())) d.set(x, 3, z + side.dz(), Stuff.PLANKS, Shape.ARCH, side.opposite());
	}

	/** Goods under an awning on both sides of the door. */
	private void front() {
		Stuff[] goods = look.culture() == Culture.GOBLIN ? new Stuff[] {Stuff.POT, Stuff.BONE, Stuff.IRON, Stuff.POT, Stuff.SKULL}
			: look.culture() == Culture.DWARF ? new Stuff[] {Stuff.POT, Stuff.STONE, Stuff.ANVIL, Stuff.POT, Stuff.TRIM} : new Stuff[] {Stuff.HAY, Stuff.PUMPKIN, Stuff.POT, Stuff.PLANT, Stuff.HAY};
		for (int side = -1; side <= 1; side += 2) for (int i = 0; i < 5; i++) {
			int x = side * (6 + i);
			d.set(x, 3, hz, i % 2 == 0 ? Stuff.CLOTH : Stuff.COLORS);
			if (i == 0 || i == 4) {
				d.set(x, 0, hz, Stuff.BASE);
				for (int y = 1; y <= 2; y++) d.set(x, y, hz, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
				continue;
			}
			d.set(x, 0, hz, Stuff.BASE).set(x, 1, hz, Brick.of(goods[i], goods[i] == Stuff.SKULL ? Side.UP : Side.SOUTH));
			d.set(x, 2, hz, Stuff.AIR);
		}
	}

	/** Tables, papers and stores on the gallery above the stalls. */
	private void upstairs() {
		for (int side = -1; side <= 1; side += 2) {
			Room room = new Room(side < 0 ? -BACK : COUNTER, -BACK, side < 0 ? -COUNTER : BACK, BACK, STOREY);
			Rooms.line(d, room, List.of(Rooms.SHELVES, Rooms.one(Stuff.MAPS), Rooms.TABLE, Rooms.CHAIR, Rooms.SHELVES, Rooms.one(Stuff.POT), Rooms.two(Stuff.TIMBER, Stuff.TIMBER), Rooms.PLANT, Rooms.SHELVES, Rooms.TABLE, Rooms.CHAIR,
				Rooms.two(Stuff.CLOTH, Stuff.COLORS), Rooms.one(Stuff.LOOM), Rooms.SHELVES, Rooms.one(Stuff.POT)), side < 0 ? 30 : 8, 2, (x, z) -> z <= -BACK + 1 && x >= BACK - 5 || Math.abs(x) == COUNTER);
			for (int z = -5; z <= 7; z += 6) Rooms.board(d, side < 0 ? -10 : 9, side < 0 ? -9 : 10, z, STOREY);
			Rooms.light(d, room, 3, lamp());
		}
	}

	/** One that is cut into the rock. */
	void carve(Decay decay) {
		for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
			int ax = Math.abs(x), az = Math.abs(z);
			boolean edgeX = ax == HALF, edgeZ = az == HALF, edge = edgeX || edgeZ, pillar = edge && (edgeX && edgeZ || Math.floorMod(edgeX ? z : x, 4) == 2);
			d.set(x, -1, z, Stuff.BASE);
			d.set(x, 0, z, edge ? Stuff.BASE : ax == HALF - 1 || az == HALF - 1 || ax == 4 ? Stuff.TRIM : Stuff.FLOOR);
			for (int y = 1; y < HIGH; y++) d.set(x, y, z, !edge ? Stuff.AIR : y == 6 ? Stuff.CARVED : pillar ? Stuff.TRIM : y == 1 ? Stuff.BASE : look.pick(x * 7 + y * 3 + z * 11, 14) == 0 ? Stuff.OVERGROWN : Stuff.STONE);
			boolean rib = ax == 6 || az == 4 || az == 10;
			d.set(x, HIGH, z, edge || rib ? Stuff.TRIM : Stuff.STONE);
			if (rib && !edge) d.set(x, HIGH - 1, z, Stuff.TRIM, Shape.SHELF, Side.SOUTH);
		}
		for (int side = -1; side <= 1; side += 2) for (int z = -4; z <= 4; z += 8) {
			column(side * 6, z, 0, HIGH);
			for (int y : new int[] {1, 5, 6, HIGH - 1}) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if (dx * dz == 0 && y > 1 && d.isFree(side * 6 + dx, y, z + dz)) d.set(side * 6 + dx, y, z + dz, Stuff.TRIM);
		}
		boolean open = decay != Decay.WHOLE && decay != Decay.ROBBED;
		if (!open) {
			// The stalls are booths of stone, with a roof of their own.
			for (int side = -1; side <= 1; side += 2) for (int[] bay : BAYS) for (int z = bay[0]; z <= bay[1]; z++) for (int x = COUNTER; x < HALF; x++) {
				d.set(side * x, 4, z, x == COUNTER ? Stuff.CARVED : Stuff.TRIM);
				d.set(side * x, 5, z, Stuff.TRIM, Shape.SLAB, Side.SOUTH);
			}
			inside(3);
			for (int side = -1; side <= 1; side += 2) {
				for (int z = -6; z <= 6; z += 6) chandelier(side * 2, 7, z);
				statue(side * 4, HALF - 2, Side.NORTH);
				statue(side * 9, HALF - 2, Side.NORTH);
				for (int x = 2; x <= 10; x += 4) banner(side * x, 9, -HALF + 1, Side.SOUTH);
				for (int z = -8; z <= 8; z += 4) banner(side * (HALF - 1), 9, z, side < 0 ? Side.EAST : Side.WEST);
			}
		}
		for (int side = -1; side <= 1; side++) for (int y = 1; y <= 3; y++) d.set(side, y, HALF, y == 3 ? Stuff.CARVED : Stuff.TRIM);
		d.set(0, 1, HALF, open ? Brick.AIR : Brick.of(Stuff.PLANKS, Shape.DOOR, Side.SOUTH)).set(0, 2, HALF, Stuff.AIR);
		if (!open) return;
		for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
			boolean edge = Math.abs(x) == HALF || Math.abs(z) == HALF;
			// Rock stands behind these walls, so they are marked but never opened.
			for (int y = 1; y < HIGH && edge; y++) if (d.isSolid(x, y, z) && look.pick(x * 7 + y * 3 + z * 11, 5) < 2) d.set(x, y, z, decay == Decay.EMPTY ? Stuff.OVERGROWN : Stuff.SCORCHED);
			if (!edge && x != 0 && Math.max(Math.abs(x), Math.abs(z)) > 1 && d.isFree(x, 1, z) && look.pick(x * 31 + z * 17, 8) == 0) d.set(x, 1, z, decay == Decay.EMPTY && (x + z & 1) == 0 ? Stuff.COBWEB : Stuff.RUBBLE);
		}
	}

	private void statue(int x, int z, Side front) {
		d.set(x, 1, z, Stuff.TRIM).set(x, 2, z, Stuff.STONE).set(x, 3, z, Stuff.CARVED).set(x, 4, z, Stuff.TRIM, Shape.STAIR, front.opposite());
	}

	/** The stalls, the bank and the boards. */
	private void inside(int lampHeight) {
		for (int z = -8; z <= BACK; z++) for (int x = -1; x <= 1; x++) d.set(x, 0, z, x == 0 ? Stuff.CLOTH : Stuff.COLORS);
		for (Stall stall : Stall.values()) stall(stall);
		bank();
		for (int side = -1; side <= 1; side += 2) {
			board(side);
			// Somewhere to sit beside the door.
			for (int x = 4; x <= 6; x++) if (d.isFree(side * x, 1, BACK)) d.set(side * x, 1, BACK, x == 5 ? Brick.of(Stuff.PLANT) : Brick.of(Stuff.PLANKS, Shape.STAIR, Side.SOUTH));
			for (int[] bay : BAYS) d.hang(side * TRADER, lampHeight, bay[2] + 1, lamp());
			d.hang(side * 4, lampHeight, BACK - 1, lamp());
			d.hang(side * 4, lampHeight, BANK - 1, lamp());
			d.hang(side * (COUNTER + 1), lampHeight, BANK - 1, lamp());
		}
	}

	private void stall(Stall stall) {
		int side = side(stall), from = BAYS[stall.ordinal() / 2][0], to = BAYS[stall.ordinal() / 2][1], counter = side * COUNTER, back = side * BACK;
		Side in = side < 0 ? Side.EAST : Side.WEST;
		boolean goblin = look.culture() == Culture.GOBLIN;
		for (int z = from; z <= to; z++) {
			boolean end = z == from || z == to;
			d.set(counter, 1, z, end ? Brick.of(Stuff.TIMBER, Side.UP) : Brick.of(Stuff.PLANKS, Shape.SHELF));
			// Striped cloth above the counter, on two posts.
			d.set(counter, 3, z, Math.floorMod(z, 2) == 0 ? Stuff.CLOTH : Stuff.COLORS);
			if (end) d.set(counter, 2, z, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
		}
		// The stalls have walls between them.
		if (stall.ordinal() < 4) {
			int z = from - 1;
			for (int x = TRADER; x <= BACK; x++) partition(side * x, 0, z);
		}
		Brick[] shown = switch (stall) {
			case FOOD -> new Brick[] {Brick.of(goblin ? Stuff.SKULL : Stuff.CAKE, goblin ? Side.UP : Side.SOUTH), Brick.of(Stuff.POT, in)};
			case ANIMALS -> new Brick[] {Brick.of(Stuff.PLANT), null};
			case METALS -> new Brick[] {Brick.of(Stuff.CANDLE), null};
			case ARMS -> new Brick[] {null, Brick.of(Stuff.CANDLE)};
			case MATERIALS -> new Brick[] {Brick.of(Stuff.POT, in), null};
			default -> new Brick[] {Brick.of(Stuff.CANDLE), Brick.of(Stuff.SKULL, Side.UP)};
		};
		if (shown[0] != null) d.set(counter, 2, from + 1, shown[0]);
		if (shown[1] != null) d.set(counter, 2, to - 1, shown[1]);
		List<Rooms.Piece> goods = switch (stall) {
			case FOOD -> List.of(Rooms.LARDER, Rooms.two(goblin ? Stuff.BONE : Stuff.HAY, goblin ? Stuff.SKULL : Stuff.PUMPKIN), Rooms.one(Stuff.SMOKER), Rooms.LARDER, Rooms.one(Stuff.CAULDRON), Rooms.one(Stuff.POT));
			case ANIMALS -> List.of(Rooms.two(Stuff.HAY, Stuff.HAY), Rooms.one(Stuff.HAY), Rooms.one(Stuff.CAULDRON), Rooms.one(Stuff.COMPOST), Rooms.one(Stuff.HAY));
			case METALS -> List.of(Rooms.one(Stuff.FORGE), Rooms.two(Stuff.IRON, Stuff.LANTERN), Rooms.one(Stuff.ANVIL), Rooms.one(Stuff.GOLD), Rooms.one(Stuff.CAULDRON), Rooms.one(Stuff.FORGE));
			case ARMS -> List.of(Rooms.one(Stuff.GRINDSTONE), Rooms.one(Stuff.FLETCHING), Rooms.one(Stuff.SMITHING), Rooms.two(Stuff.TIMBER, Stuff.LANTERN), Rooms.one(Stuff.ANVIL), Rooms.one(Stuff.POT));
			case MATERIALS -> List.of(Rooms.two(Stuff.TIMBER, Stuff.TIMBER), Rooms.two(Stuff.CLOTH, Stuff.COLORS), Rooms.one(Stuff.LOOM), Rooms.two(Stuff.STONE, Stuff.CARVED));
			default -> List.of(Rooms.SHELVES, Rooms.one(Stuff.STILL), Rooms.two(Stuff.GOLD, Stuff.CANDLE), Rooms.SHELVES);
		};
		int next = 0;
		for (int z = from; z <= to && next < goods.size(); z++) if (d.isFree(back, 1, z) && goods.get(next).place(d, back, 0, z, in)) next++;
		// Hung high enough to be seen from the nave.
		for (int z = from + 1; z < to; z++) if (look.culture() != Culture.ELF && z % 2 == 0) banner(back, 3, z, in);
		if (stall == Stall.ANIMALS) {
			// A pen along the wall.
			for (int z = from; z <= to; z++) d.set(side * (BACK - 1), 1, z, z == to ? Brick.of(Stuff.PLANKS, Shape.GATE, in) : Brick.of(Stuff.PLANKS, Shape.FENCE));
		}
	}

	/** A counter behind bars, and gold for everyone to see. */
	private void bank() {
		for (int x = -2; x <= 2; x++) {
			d.set(x, 1, BANK, Math.abs(x) == 2 ? Brick.of(Stuff.CARVED) : Brick.of(Stuff.TRIM));
			for (int y = 2; y <= 3; y++) d.set(x, y, BANK, Math.abs(x) == 2 ? Brick.of(Stuff.TRIM) : y == 3 || Math.abs(x) == 1 ? Brick.of(Stuff.BARS) : Brick.AIR);
			d.set(x, 1, -BACK, x == 0 ? Brick.of(Stuff.IRON) : Math.abs(x) == 1 ? Brick.of(Stuff.SHELF) : Brick.of(Stuff.GOLD));
		}
		for (int side = -1; side <= 1; side += 2) d.set(side * 2, 2, -BACK, Stuff.CANDLE);
	}

	/** Two boards beside the bank with room for six notices each. */
	private void board(int side) {
		for (int x = 3; x <= 5; x++) {
			for (int y = 1; y <= 3; y++) d.set(side * x, y, BANK, y == 1 ? Brick.of(Stuff.TIMBER, Side.UP) : Brick.of(Stuff.PLANKS));
			for (int y = 2; y <= 3; y++) d.set(side * x, y, BANK + 1, Brick.of(Stuff.NOTICE, Side.SOUTH));
		}
	}
}
