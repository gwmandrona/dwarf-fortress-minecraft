package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.building.Mass.Roof;
import io.github.gwmandrona.dfworlds.building.Rooms.Kept;
import io.github.gwmandrona.dfworlds.building.Rooms.Room;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.List;

/**
 * Houses of guilds, each made for its craft: rows of stills under a high gallery, two forges that face each other, trophies over long tables,
 * and an old storehouse with more below it than above. All have a chest for the guild behind the place where its keeper stands.
 */
final class GuildHouse extends Hall {
	/** The floor of the cellar below the thieves' den. */
	static final int CELLAR = -6;
	private final boolean large;
	private final int x0, x1, z0, z1, up, back, front;
	private final Kept kept;

	GuildHouse(Drawing d, Look look, int width, int depth, int storeys) {
		super(d, look, width, depth, storeys);
		large = hx > 10;
		x0 = -hx + 2;
		x1 = hx - 2;
		z0 = large ? -hz + 3 : -hz + 2;
		z1 = large ? hz - 4 : hz - 2;
		// The wings have one floor less, so the steps are in the middle.
		up = large ? 5 : x1;
		back = -hz + 2;
		front = large ? hz - 2 : z1;
		kept = clear(up, back);
	}

	/** Where the keeper of the house stands, from its middle, with the door in the south. */
	static int[] keeper(int depth) { return new int[] {0, -depth / 2 + 3}; }

	private void frame(Frame.Style style, Roof roof, int sides) {
		raise(style, body(6, storeys, roof));
		door();
		sides(sides);
		stairs(up, back, storeys);
	}

	/** Bright cloth, a chest and banners: the first thing that a guest sees. */
	private void seat() {
		for (int x = -1; x <= 1; x++) for (int z = back; z <= back + 1; z++) if (d.isSolid(x, 0, z)) d.set(x, 0, z, Math.abs(x) == 1 ? Stuff.COLORS : Stuff.CLOTH);
		d.set(0, 1, back, Brick.of(Stuff.BARREL, Side.SOUTH));
		for (int side = -1; side <= 1; side += 2) banner(side * 2, 3, large ? z0 : back, Side.SOUTH);
	}

	private void upstairs(List<List<Rooms.Piece>> rooms) {
		for (int storey = 1; storey < storeys; storey++) chambers(storey * STOREY, -up, back, up, front, rooms);
	}

	/** Set in the floor of the hall: a ring with a bright middle. */
	private void inlay(Stuff ring, Stuff middle) {
		for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
			if (!d.isSolid(x, 0, z)) continue;
			int far = Math.abs(x) + Math.abs(z);
			if (far == 3 || far == 2 && x != 0 && z != 0) d.set(x, 0, z, ring);
			else if (far == 0) d.set(x, 0, z, middle);
		}
	}

	void alchemists() {
		frame(Frame.stoneStyle(look), Roof.HIP, 5);
		inlay(Stuff.TRIM, Stuff.GLOW);
		seat();
		Room room = new Room(x0, z0, x1, z1, 0);
		if (large) {
			// Benches with stills down both wings, and a bed of herbs along the windows of one.
			for (int side = -1; side <= 1; side += 2) {
				for (int x = 6; x <= 10; x += 4) {
					for (int z = -1; z <= 1; z++) {
						int at = side * x;
						d.set(at, 1, z, Brick.of(Stuff.PLANKS, Shape.SHELF));
						if (z != 0) d.set(at, 2, z, z < 0 ? Stuff.STILL : side < 0 ? Stuff.CANDLE : Stuff.PLANT);
						d.add(at + side, 1, z, z == 0 ? Brick.of(Stuff.PLANKS, Shape.STAIR, side < 0 ? Side.WEST : Side.EAST) : Brick.of(Stuff.AIR));
					}
				}
			}
			if (hasChimney()) hearth(-hx, -2, Side.EAST);
		} else {
			d.set(-3, 1, 1, Brick.of(Stuff.PLANKS, Shape.SHELF)).set(-3, 2, 1, Stuff.STILL);
			d.set(-3, 1, 2, Brick.of(Stuff.PLANKS, Shape.SHELF)).set(-3, 2, 2, Stuff.CANDLE);
		}
		Rooms.line(d, room, List.of(Rooms.one(Stuff.CAULDRON), Rooms.SHELVES, Rooms.one(Stuff.STILL), Rooms.LARDER, Rooms.PLANT, Rooms.one(Stuff.FURNACE), Rooms.SHELVES, Rooms.one(Stuff.CAULDRON), Rooms.LARDER, Rooms.PLANT, Rooms.one(Stuff.COMPOST)),
			room.width() + 1, large ? 2 : 1, kept);
		if (storeys > 1) {
			gallery(1, -2, -1, 2, 1);
			chandelier(0, STOREY, 0);
		}
		for (int storey = 1; storey < storeys; storey++) {
			int y = storey * STOREY;
			Room above = new Room(-up, back, up, front, y);
			Rooms.line(d, above, List.of(Rooms.SHELVES, Rooms.SHELVES, Rooms.TABLE, Rooms.CHAIR, Rooms.one(Stuff.STILL), Rooms.SHELVES, Rooms.one(Stuff.MAPS), Rooms.PLANT, Rooms.SHELVES, Rooms.TABLE, Rooms.one(Stuff.CAULDRON), Rooms.SHELVES),
				above.width() + 1, 1, (x, z) -> z <= back + 1 && x >= up - 5);
			Rooms.light(d, above, 3, lamp());
		}
		Rooms.light(d, room, 3, lamp());
		ornaments();
	}

	void smiths() {
		frame(Frame.stoneStyle(look), Roof.ALONG_Z, 6);
		inlay(Stuff.IRON, Stuff.CARVED);
		seat();
		Room room = new Room(x0, z0, x1, z1, 0);
		if (large) {
			for (int side = -1; side <= 1; side += 2) {
				// A great forge at the end of each wing: a pit of fire behind bars, bellows, and a hood of stone over it.
				Side in = side < 0 ? Side.EAST : Side.WEST;
				int wall = side * x1;
				for (int z = -2; z <= 1; z++) {
					boolean fire = z == -1 || z == 0;
					d.set(wall, 0, z, Stuff.BASE);
					d.set(wall, 1, z, fire ? Brick.of(Stuff.HEARTH, in) : Brick.of(Stuff.FORGE, in));
					d.set(wall, 2, z, fire ? Brick.of(Stuff.BARS) : Brick.of(Stuff.TRIM));
					d.set(wall, 3, z, Stuff.TRIM);
					d.add(wall - side, 3, z, Brick.of(Stuff.TRIM, Shape.ARCH, in.opposite()));
				}
				d.set(side * 8, 1, -1, Brick.of(Stuff.ANVIL, Side.NORTH));
				d.set(side * 8, 1, 1, Stuff.CAULDRON);
				for (int z = z0 + 2; z <= z1; z += 4) if (d.isFree(side * 4, 1, z)) column(side * 4, z, 0, STOREY);
			}
		} else {
			d.set(3, 1, 2, Brick.of(Stuff.ANVIL, Side.NORTH));
			d.set(-3, 1, 2, Stuff.CAULDRON);
		}
		Rooms.line(d, room, List.of(Rooms.one(Stuff.SMITHING), Rooms.two(Stuff.IRON, Stuff.LANTERN), Rooms.one(Stuff.FORGE), Rooms.one(Stuff.GRINDSTONE), Rooms.one(Stuff.CAULDRON), Rooms.one(Stuff.FORGE), Rooms.one(Stuff.ANVIL), Rooms.one(Stuff.POT), Rooms.BENCH, Rooms.one(Stuff.SMITHING)),
			room.width() + 1, large ? 2 : 1, kept);
		upstairs(List.of(List.of(Rooms.TABLE, Rooms.CHAIR, Rooms.SHELVES, Rooms.two(Stuff.IRON, Stuff.GOLD), Rooms.one(Stuff.MAPS), Rooms.one(Stuff.POT)), Rooms.SLEEPING));
		Rooms.light(d, room, 3, lamp());
		if (!isDry()) turret();
		ornaments();
	}

	void hunters() {
		frame(Frame.publicStyle(look), Roof.ALONG_X, 3);
		seat();
		Room room = new Room(x0, z0, x1, z1, 0);
		if (large) {
			for (int side = -1; side <= 1; side += 2) Rooms.board(d, side < 0 ? -9 : 6, side < 0 ? -6 : 9, 1, 0);
			if (hasChimney()) {
				hearth(hx, -2, Side.WEST);
				hearth(-hx, -2, Side.EAST);
			}
			// Hides stretched on frames.
			for (int side = -1; side <= 1; side += 2) for (int x = 6; x <= 9; x += 3) {
				if (!d.isFree(side * x, 1, z0) || !d.isFree(side * x, 2, z0)) continue;
				d.set(side * x, 1, z0, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
				d.set(side * x, 2, z0, Stuff.CLOTH);
			}
		} else {
			Rooms.board(d, 2, 4, 2, 0);
		}
		// Whatever they brought home stands on pillars and along the walls.
		for (int side = -1; side <= 1; side += 2) {
			int x = side * 3;
			if (!d.isFree(x, 1, z0) || kept.keeps(x, z0)) continue;
			d.set(x, 1, z0, Brick.of(Stuff.BONE, Side.UP));
			d.set(x, 2, z0, Brick.of(Stuff.SKULL, Side.UP));
		}
		Rooms.line(d, room, List.of(Rooms.one(Stuff.FLETCHING), Rooms.two(Stuff.BONE, Stuff.SKULL), Rooms.one(Stuff.SMOKER), Rooms.one(Stuff.CAULDRON), Rooms.two(Stuff.HAY, Stuff.HAY), Rooms.LARDER, Rooms.two(Stuff.TIMBER, Stuff.SKULL), Rooms.one(Stuff.MAPS), Rooms.BENCH, Rooms.one(Stuff.POT)),
			room.width() + 1, large ? 2 : 1, kept);
		upstairs(List.of(Rooms.SLEEPING, List.of(Rooms.BED, Rooms.two(Stuff.BONE, Stuff.SKULL), Rooms.one(Stuff.FLETCHING), Rooms.BED, Rooms.one(Stuff.POT))));
		Rooms.light(d, room, 3, lamp());
		ornaments();
	}

	/** From outside it is a storehouse that has seen better days. */
	void thieves() {
		// The cellar first, because the way down opens its ceiling.
		int reach = Math.min(hx, 6) - 1, deep = hz - 1;
		for (int x = -reach - 1; x <= reach + 1; x++) {
			for (int z = -deep - 1; z <= deep + 1; z++) {
				boolean edge = Math.abs(x) > reach || Math.abs(z) > deep;
				d.set(x, CELLAR, z, edge ? Stuff.BASE : (x * 3 + z * 5 & 7) < 3 ? Stuff.BASE : Stuff.STONE);
				for (int y = CELLAR + 1; y < -1; y++) d.set(x, y, z, edge ? (x + y + z & 3) == 0 ? Stuff.BASE : Stuff.STONE : Stuff.AIR);
				d.set(x, -1, z, Stuff.BASE);
			}
		}
		Frame.Style style = Frame.publicStyle(look);
		raise(style, List.of(new Mass(-hx + 1, -hz + 1, hx - 1, hz - 1, storeys, roof(Roof.ALONG_X)), new Mass(-2, hz - 4, 2, hz, 1, roof(Roof.ALONG_Z))));
		door();
		stairs(up, back, storeys);
		Room room = new Room(x0, z0, x1, z1, 0);
		// Goods that nobody has asked for in years, and a ladder behind them.
		int lx = -x1, lz = z1;
		for (int y = CELLAR + 1; y <= 0; y++) d.set(lx, y, lz, Brick.of(Stuff.LADDER, Side.EAST)).set(lx - 1, y, lz, Stuff.STONE);
		d.set(lx, 1, lz, Stuff.AIR).set(lx, 2, lz, Stuff.AIR);
		d.set(lx, 1, lz - 2, Brick.of(Stuff.BARREL, Side.UP)).set(lx, 2, lz - 2, Brick.of(Stuff.BARREL, Side.EAST));
		d.set(-3, 1, 0, Brick.of(Stuff.BARREL, Side.UP)).set(3, 1, 0, Stuff.HAY).set(3, 2, 0, Stuff.HAY).set(3, 1, 1, Brick.of(Stuff.BARREL, Side.UP));
		Rooms.line(d, room, List.of(Rooms.two(Stuff.HAY, Stuff.HAY), Rooms.one(Stuff.POT), Rooms.two(Stuff.TIMBER, Stuff.TIMBER), Rooms.one(Stuff.POT), Rooms.LARDER, Rooms.one(Stuff.CAULDRON), Rooms.one(Stuff.HAY), Rooms.one(Stuff.POT)), room.width() + 2, 2,
			(x, z) -> kept.keeps(x, z) || x <= lx + 1 && z >= lz - 3 || x == 0 && z <= back + 1);
		d.set(0, 1, back, Brick.of(Stuff.BARREL, Side.SOUTH));
		upstairs(List.of(Rooms.SLEEPING));
		Rooms.light(d, room, 3, lamp());
		// Below, they live well.
		Room cellar = new Room(-reach, -deep, reach, deep, CELLAR);
		Rooms.rug(d, -2, -2, 2, 2, CELLAR);
		Rooms.board(d, -3, 0, 2, CELLAR);
		Rooms.line(d, cellar, List.of(Rooms.two(Stuff.GOLD, Stuff.CANDLE), Rooms.SHELVES, Rooms.one(Stuff.BARREL), Rooms.BED, Rooms.one(Stuff.MAPS), Rooms.SHELVES, Rooms.BED, Rooms.one(Stuff.POT), Rooms.two(Stuff.CLOTH, Stuff.COLORS), Rooms.one(Stuff.TABLE), Rooms.CHAIR, Rooms.one(Stuff.POT)),
			cellar.width() + 1, 2, (x, z) -> x <= lx + 1 && z >= lz - 1);
		Rooms.light(d, cellar, 3, lamp());
		ornaments();
	}
}
