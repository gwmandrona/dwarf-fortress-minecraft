package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.ship.Harbor;

/**
 * Draws harbors: the quay with its houses, the piers, a crane, a shipwright's slip and a lighthouse. Coordinates are
 * those of {@link Harbor}, and y 0 is the quay.
 */
public final class Waterfront {
	/** Where the harbormaster stands, before the office. */
	public static final int[] MASTER = {-6, -4}, SMALL_MASTER = {-3, -2};
	private static final int SEABED = Harbor.BOTTOM - Harbor.LEVEL;

	private final Drawing d = new Drawing();
	private final Look look;
	private final Harbor harbor;

	private Waterfront(Look look, Harbor harbor) {
		this.look = look;
		this.harbor = harbor;
	}

	public static Drawing draw(Look look, Harbor harbor, Decay decay) {
		Waterfront front = new Waterfront(look, harbor);
		front.quay();
		if (harbor.large()) front.large(decay);
		else front.small(decay);
		if (decay == Decay.EMPTY || decay == Decay.SACKED || decay == Decay.BURNT) front.wear(decay);
		return front.d.finish();
	}

	private Brick post() { return Brick.of(Stuff.TIMBER, Side.UP); }

	private void quay() {
		int half = harbor.half();
		for (int x = -half; x <= half; x++) {
			for (int z = -harbor.back(); z <= Harbor.EDGE; z++) {
				boolean edge = z == Harbor.EDGE || z > 0 && Math.abs(x) == half;
				d.set(x, 0, z, edge ? Stuff.TRIM : (x + 60) % 7 == 0 && z > -5 ? Stuff.STONE : Stuff.PAVING);
				if (edge) for (int y = SEABED; y < 0; y++) d.set(x, y, z, y == -1 ? Stuff.STONE : Stuff.BASE);
			}
		}
		// Bollards with a lamp here and there.
		for (int x = -half + 1; x < half; x += 5) {
			if (isPier(x, Harbor.EDGE + 1)) continue;
			d.set(x, 1, Harbor.EDGE, Brick.of(Stuff.TRIM, Shape.WALL));
			if (Math.floorMod(x + half, 10) == 1) d.set(x, 2, Harbor.EDGE, Stuff.LANTERN);
		}
		// Steps down to the water for those who come in a small boat, or swimming.
		int steps = harbor.large() ? 8 : 5;
		for (int i = 0; i < 3; i++) {
			d.set(steps + i, -i, Harbor.EDGE + 1, Stuff.STONE, Shape.STAIR, Side.WEST);
			for (int y = SEABED; y < -i; y++) d.set(steps + i, y, Harbor.EDGE + 1, Stuff.BASE);
		}
	}

	private boolean isPier(int x, int z) {
		if (!harbor.large()) return Math.abs(x) <= 1 && z > Harbor.EDGE && z <= harbor.pierEnd() || x > 1 && x <= 3 && z > harbor.pierEnd() - 3 && z <= harbor.pierEnd();
		if (Math.abs(x) <= 2 && z > Harbor.EDGE && z <= harbor.pierEnd()) return true;
		return Math.abs(x) <= 8 && z > harbor.pierEnd() - 4 && z <= harbor.pierEnd() || Math.abs(x) >= 15 && Math.abs(x) <= 17 && z > Harbor.EDGE && z <= 28;
	}

	private void piers() {
		int end = harbor.pierEnd();
		for (int z = Harbor.EDGE + 1; z <= end; z++) {
			for (int x = -harbor.half(); x <= harbor.half(); x++) {
				if (!isPier(x, z)) continue;
				boolean side = !isPier(x - 1, z) || !isPier(x + 1, z) || !isPier(x, z + 1);
				d.set(x, 0, z, side ? Brick.of(Stuff.BEAM, !isPier(x, z + 1) ? Side.EAST : Side.SOUTH) : Brick.of(Stuff.FLOOR));
				boolean corner = (!isPier(x - 1, z) || !isPier(x + 1, z)) && (Math.floorMod(z, 5) == 0 || !isPier(x, z + 1));
				if (!corner) continue;
				for (int y = SEABED; y < 0; y++) d.set(x, y, z, post());
				boolean lamp = Math.floorMod(z, 10) == 0 || z == end;
				d.set(x, 1, z, lamp ? post() : Brick.of(Stuff.PLANKS, Shape.FENCE));
				if (lamp) d.set(x, 2, z, Brick.of(Stuff.PLANKS, Shape.FENCE)).set(x, 3, z, Stuff.LANTERN);
			}
		}
	}

	private void barrels(int x, int z, int salt) {
		int[][] spots = {{0, 0}, {1, 0}, {0, 1}, {1, 1}, {2, 0}};
		for (int i = 0; i < spots.length; i++) {
			if (look.pick(500 + salt * 7 + i, 4) == 0) continue;
			int bx = x + spots[i][0], bz = z + spots[i][1];
			boolean crate = look.pick(530 + salt * 5 + i, 3) == 0;
			d.set(bx, 1, bz, crate ? Stuff.HAY : Stuff.BARREL);
			if (i < 2 && look.pick(560 + salt + i, 2) == 0) d.set(bx, 2, bz, Stuff.BARREL);
		}
	}

	/** Puts a whole house on the quay, with its door to the sea. @param z of the middle */
	private void house(Kind kind, int x, int z, int width, int depth, int storeys, Decay decay) {
		Look own = new Look(look.culture(), look.region(), kind, look.wealth(), look.taste() + x * 31 + z);
		Architect.draw(own, width, depth, storeys, decay).each((hx, hy, hz, brick) -> {
			int at = z + hz;
			// Eaves and cellars that reach over the edge of the quay stay away.
			if (hy < 0 && !harbor.isQuay(x + hx, at)) return;
			d.set(x + hx, hy, at, brick);
		});
	}

	private void small(Decay decay) {
		piers();
		house(Kind.FISHERY, -3, -7, 9, 7, 1, decay);
		barrels(4, -4, 1);
		barrels(6, -1, 2);
		rack(6, -9);
		light(8, 1);
	}

	private void large(Decay decay) {
		piers();
		house(Kind.MAP_ROOM, -7, -11, 11, 9, 2, decay);
		house(Kind.CARPENTRY, 8, -11, 13, 9, 2, decay);
		crane(12, 0);
		barrels(5, -2, 1);
		barrels(16, -4, 2);
		barrels(-1, -4, 3);
		barrels(-5, harbor.pierEnd() - 2, 4);
		stall(3, -4, 1);
		stall(-14, -9, 2);
		slip();
		lighthouse(-harbor.half() + 4, -13);
		rack(18, -14);
	}

	/** A table under an awning, where the catch and foreign goods are sold. */
	private void stall(int x, int z, int salt) {
		for (int dx = -1; dx <= 1; dx += 2) for (int y = 1; y <= 2; y++) d.set(x + dx * 2, y, z + 1, Brick.of(Stuff.PLANKS, Shape.FENCE)).set(x + dx * 2, y, z - 1, Brick.of(Stuff.PLANKS, Shape.FENCE));
		for (int dx = -2; dx <= 2; dx++) for (int dz = -1; dz <= 1; dz++) d.set(x + dx, 3, z + dz, dx % 2 == 0 ? Stuff.CLOTH : Stuff.PLASTER);
		for (int dx = -1; dx <= 1; dx++) d.set(x + dx, 1, z + 1, look.pick(600 + salt * 5 + dx, 2) == 0 ? Brick.of(Stuff.BARREL) : Brick.of(Stuff.PLANKS, Shape.LID));
	}

	/** Fish hung up to dry, or nets. */
	private void rack(int x, int z) {
		for (int i = 0; i <= 4; i += 4) for (int y = 1; y <= 3; y++) d.set(x - 2 + i, y, z, Brick.of(Stuff.PLANKS, Shape.FENCE));
		for (int i = 1; i <= 3; i++) {
			d.set(x - 2 + i, 3, z, Brick.of(Stuff.PLANKS, Shape.FENCE));
			d.set(x - 2 + i, 2, z, Stuff.COBWEB);
		}
	}

	private void light(int x, int z) {
		for (int y = 1; y <= 4; y++) d.set(x, y, z, post());
		d.set(x, 5, z, Stuff.CAMPFIRE);
		for (Side side : new Side[] {Side.NORTH, Side.SOUTH, Side.WEST, Side.EAST}) d.set(x + side.dx(), 4, z + side.dz(), Brick.of(Stuff.PLANKS, Shape.LID, side.opposite()));
	}

	/** A crane that a wheel turns, with a load on its chain. */
	private void crane(int x, int z) {
		for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) d.set(x + dx, 1, z + dz, dx == 0 && dz == 0 ? post() : Brick.of(Stuff.PLANKS, Shape.SLAB));
		for (int y = 2; y <= 8; y++) d.set(x, y, z, post());
		for (int out = -3; out <= 7; out++) d.set(x, 9, z + out, Brick.of(Stuff.TIMBER, Side.SOUTH));
		for (int i = 1; i <= 3; i++) d.set(x, 9 - i, z + 4 - i, Brick.of(Stuff.PLANKS, Shape.ARCH, Side.SOUTH));
		// What keeps it from falling over.
		for (int dx = -1; dx <= 1; dx++) for (int y = 7; y <= 8; y++) d.set(x + dx, y, z - 3, Stuff.BASE);
		for (int y = 5; y <= 8; y++) d.set(x, y, z + 7, Brick.of(Stuff.CHAIN, Side.UP));
		d.set(x, 4, z + 7, Stuff.BARREL);
		for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) if (dy != 0 || dz != 0) d.set(x + 1, 4 + dy, z + dz, Brick.of(dy * dz == 0 ? Stuff.PLANKS : Stuff.TIMBER, dy * dz == 0 ? Shape.FENCE : Shape.FULL));
		d.set(x + 1, 4, z, Brick.of(Stuff.TIMBER, Side.EAST));
	}

	/** The ribs of a ship that is not finished yet, on a ramp in the corner of the quay. */
	private void slip() {
		int x = -14;
		for (int z = -4; z <= Harbor.EDGE; z++) d.set(x, 1, z, Brick.of(Stuff.TIMBER, Side.SOUTH));
		for (int z = -4; z <= Harbor.EDGE; z += 2) {
			int half = z < -2 ? 1 : 2;
			for (int side = -1; side <= 1; side += 2) {
				for (int out = 1; out <= half; out++) d.set(x + side * out, 1, z, Stuff.PLANKS, Shape.STAIR, side < 0 ? Side.WEST : Side.EAST);
				for (int y = 2; y <= 3; y++) d.set(x + side * (half + 1), y, z, Brick.of(Stuff.PLANKS, Shape.FENCE));
				if (z < 0) d.set(x + side * (half + 1), 2, z, Stuff.PLANKS).set(x + side * (half + 1), 2, z + 1, Stuff.PLANKS);
			}
		}
		d.set(x - 5, 1, -2, Stuff.SAW, Side.EAST);
		for (int i = 0; i < 4; i++) d.set(x - 5, 1 + i / 3, 0 + i % 3, Brick.of(Stuff.BEAM, Side.SOUTH));
	}

	/** A round tower that narrows, with a fire behind glass that is seen from afar. */
	private void lighthouse(int cx, int cz) {
		int top = 21;
		for (int y = 1; y <= top; y++) {
			double radius = y <= 2 ? 3.4 : 3.1 - y * 0.035;
			for (int x = -4; x <= 4; x++) {
				for (int z = -4; z <= 4; z++) {
					double away = Math.hypot(x, z);
					if (away > radius) continue;
					boolean wall = away > radius - 1.15;
					boolean band = y / 5 % 2 == 1;
					d.set(cx + x, y, cz + z, wall ? Brick.of(y <= 2 ? Stuff.BASE : band ? Stuff.PLASTER : Stuff.STONE) : Brick.AIR);
				}
			}
			d.set(cx, y, cz, post());
			// A stair around the post in the middle.
			int[][] around = {{0, 1}, {1, 1}, {1, 0}, {1, -1}, {0, -1}, {-1, -1}, {-1, 0}, {-1, 1}};
			int[] step = around[y % 8];
			if (y < top) d.set(cx + step[0], y, cz + step[1], Brick.of(Stuff.PLANKS, Shape.SLAB));
			int[] half = around[(y + 1) % 8];
			if (y < top - 1) d.set(cx + half[0], y, cz + half[1], Brick.of(Stuff.PLANKS, Shape.SHELF));
			if (y % 6 == 4) d.set(cx, y, cz + 3, Stuff.GLASS);
		}
		d.set(cx, 1, cz + 3, Stuff.PLANKS, Shape.DOOR, Side.SOUTH).set(cx, 2, cz + 3, Stuff.AIR);
		d.set(cx, 1, cz + 2, Stuff.AIR).set(cx, 2, cz + 2, Stuff.AIR);
		// The gallery, with the light above it.
		for (int x = -4; x <= 4; x++) {
			for (int z = -4; z <= 4; z++) {
				double away = Math.hypot(x, z);
				if (away <= 4.3 && away > 2.3) d.set(cx + x, top + 1, cz + z, Brick.of(Stuff.TRIM));
				if (away <= 4.3 && away > 3.5) d.set(cx + x, top + 2, cz + z, Brick.of(Stuff.TRIM, Shape.WALL));
				if (away <= 2.3) {
					d.set(cx + x, top + 1, cz + z, x == 0 && z == 0 ? Brick.of(Stuff.STONE) : Math.abs(x) + Math.abs(z) == 1 ? Brick.of(Stuff.FLOOR) : Brick.of(Stuff.TRIM));
					boolean pillar = Math.abs(x) == 2 && Math.abs(z) == 1 || Math.abs(x) == 1 && Math.abs(z) == 2;
					boolean pane = Math.max(Math.abs(x), Math.abs(z)) == 2;
					for (int y = 2; y <= 4; y++) d.set(cx + x, top + y, cz + z, pillar ? Brick.of(Stuff.TRIM) : pane ? Brick.of(Stuff.GLASS) : Brick.AIR);
				}
				if (away <= 3.2) d.set(cx + x, top + 5, cz + z, away > 2.3 ? Brick.of(Stuff.ROOF, Shape.SLAB) : Brick.of(Stuff.ROOF));
				if (away <= 1.5) d.set(cx + x, top + 6, cz + z, away > 0.5 ? Brick.of(Stuff.ROOF, Shape.SLAB) : Brick.of(Stuff.ROOF));
			}
		}
		d.set(cx, top + 2, cz, Stuff.GLOW).set(cx, top + 3, cz, Stuff.CAMPFIRE);
		d.set(cx, top + 7, cz, Brick.of(Stuff.TRIM, Shape.WALL));
	}

	/** What wind, water and enemies leave of the piers. The houses have been worn already. */
	private void wear(Decay decay) {
		int often = decay == Decay.EMPTY ? 4 : 3;
		d.each((x, y, z, brick) -> {
			if (y < 0 || z <= Harbor.EDGE && y < 1) return;
			boolean pier = z > Harbor.EDGE, lamp = brick.stuff() == Stuff.LANTERN || brick.stuff() == Stuff.CAMPFIRE || brick.stuff() == Stuff.GLOW || brick.stuff() == Stuff.BARREL || brick.stuff() == Stuff.HAY;
			if (!lamp && !(pier && look.pick(700 + x * 13 + z * 37 + y * 101, often) == 0)) return;
			gone.add(new int[] {x, y, z});
		});
		for (int[] at : gone) {
			if (at[1] == 0) d.erase(at[0], at[1], at[2]);
			else d.set(at[0], at[1], at[2], Stuff.AIR);
		}
	}

	private final java.util.List<int[]> gone = new java.util.ArrayList<>();
}
