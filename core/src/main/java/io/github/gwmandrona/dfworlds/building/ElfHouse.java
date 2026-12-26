package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.building.Mass.Roof;
import io.github.gwmandrona.dfworlds.building.Rooms.Room;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayList;
import java.util.List;

/** Homes of elves, who fell no trees: they live in hollow trunks under a crown of leaves, or in bowers grown over with green. */
final class ElfHouse {
	private static final Side[] ROUND = {Side.NORTH, Side.EAST, Side.SOUTH, Side.WEST};

	private ElfHouse() {}

	static void draw(Drawing d, Look look, int width, int depth, int storeys) {
		if (width == depth && look.pick(31, 4) > 0) tree(d, look, width / 2, storeys);
		else bower(d, look, width, depth, storeys);
	}

	private static boolean within(int x, int z, double radius) { return x * x + z * z <= radius * radius; }

	private static boolean isBark(int x, int z, double radius) {
		return within(x, z, radius) && !(within(x + 1, z, radius) && within(x - 1, z, radius) && within(x, z + 1, radius) && within(x, z - 1, radius));
	}

	/** A trunk so wide that people live in it. */
	private static void tree(Drawing d, Look look, int half, int storeys) {
		trunk(d, look, half, storeys);
		inside(d, look, half - 1, half - 1, half, storeys);
	}

	/** The same as one high room. */
	static void hollow(Drawing d, Look look, int half, int storeys) {
		trunk(d, look, half, storeys);
		for (int storey = 1; storey < storeys; storey++) for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) if (d.stuff(x, storey * Frame.STOREY, z) == Stuff.FLOOR) d.set(x, storey * Frame.STOREY, z, Stuff.AIR);
	}

	private static void trunk(Drawing d, Look look, int half, int storeys) {
		double radius = half + 0.4;
		int top = storeys * Frame.STOREY;
		for (int x = -half; x <= half; x++) {
			for (int z = -half; z <= half; z++) {
				if (!within(x, z, radius)) {
					// Roots and ferns between them.
					if (!(z > half - 2 && Math.abs(x) <= 2)) d.set(x, 0, z, Stuff.TURF).set(x, 1, z, look.pick(x * 7 + z, 2) == 0 ? Brick.of(Stuff.BEAM, Side.UP) : Brick.of(Stuff.LEAVES));
					continue;
				}
				boolean bark = isBark(x, z, radius);
				d.set(x, -1, z, Stuff.BASE);
				for (int y = 0; y <= top; y++) {
					boolean floor = y % Frame.STOREY == 0;
					d.set(x, y, z, bark ? Brick.of(Stuff.BEAM, Side.UP) : Brick.of(floor ? Stuff.FLOOR : Stuff.AIR));
				}
			}
		}
		roots(d, look, half);
		crown(d, look, half, top);
		for (int storey = 0; storey < storeys; storey++) {
			int y = storey * Frame.STOREY;
			for (Side side : ROUND) {
				if (side == Side.SOUTH && storey == 0) continue;
				int x = side.dx() * half, z = side.dz() * half;
				for (int along = -1; along <= 1; along++) {
					int wx = x + side.dz() * along, wz = z + side.dx() * along;
					d.set(wx, y + 2, wz, along == 0 || storey > 0 ? Stuff.GLASS : Stuff.TIMBER);
					if (along == 0) d.set(wx, y + 3, wz, Stuff.GLASS);
				}
			}
		}
		door(d, half);
		d.set(half, 1, 0, Brick.of(Stuff.TIMBER, Side.SOUTH));
		d.set(half, 3, 0, Brick.of(Stuff.TIMBER, Side.SOUTH));
	}

	private static void door(Drawing d, int hz) {
		for (int side = -1; side <= 1; side += 2) for (int y = 1; y <= 3; y++) d.set(side, y, hz, Brick.of(Stuff.TIMBER, Side.UP));
		d.set(0, 0, hz, Stuff.FLOOR);
		d.set(0, 1, hz, Stuff.PLANKS, Shape.DOOR, Side.SOUTH);
		d.set(0, 2, hz, Stuff.AIR);
		d.set(0, 3, hz, Brick.of(Stuff.TIMBER, Side.EAST));
		for (int side = -1; side <= 1; side += 2) {
			d.set(side * 2, 1, hz + 1, Stuff.PLANKS, Shape.FENCE, Side.SOUTH);
			d.set(side * 2, 2, hz + 1, Brick.of(Stuff.LANTERN, Side.SOUTH));
		}
	}

	private static void roots(Drawing d, Look look, int half) {
		for (int i = 0; i < 9; i++) {
			double angle = Math.PI * 2 * (i + 0.2) / 9 + look.pick(33, 10) * 0.04;
			int x = (int) Math.round(Math.cos(angle) * (half + 1)), z = (int) Math.round(Math.sin(angle) * (half + 1));
			if (z > 0 && Math.abs(x) <= 2 || Math.abs(x) > half + 1 || Math.abs(z) > half + 1) continue;
			int height = 1 + look.pick(34 + i, 3);
			for (int y = -1; y <= height; y++) d.set(x, y, z, Brick.of(Stuff.BEAM, Side.UP));
		}
	}

	/** Branches, and leaves around them with lights in between. */
	static void crown(Drawing d, Look look, int half, int top) {
		int wide = half + 2, high = 5 + look.pick(35, 2);
		for (Side side : ROUND) {
			for (int out = half; out < wide; out++) d.set(side.dx() * out, top + 1, side.dz() * out, Brick.of(Stuff.BEAM, side));
		}
		for (int x = -wide; x <= wide; x++) {
			for (int z = -wide; z <= wide; z++) {
				for (int y = top - 1; y <= top + high; y++) {
					double up = (y - top - 1) / (double) (y > top ? high : 3), out = Math.hypot(x, z) / (wide + 0.3);
					double edge = out * out + up * up + (look.pick(x * 53 + y * 17 + z * 211, 100) - 50) * 0.0032;
					if (edge > 1 || !d.isFree(x, y, z) || within(x, z, half + 0.4) && y <= top) continue;
					// Only the shell can be seen, and the rest would be wasted.
					int kind = look.pick(x * 71 + y * 31 + z * 13, 40);
					d.set(x, y, z, kind == 0 && edge < 0.8 ? Stuff.GLOW : kind < 4 && look.pick(36, 2) == 0 ? Stuff.BLOSSOM : Stuff.LEAVES);
				}
			}
		}
	}

	private static void inside(Drawing d, Look look, int rx, int rz, int half, int storeys) {
		int back = -half + 2, steps = 2;
		for (int storey = 1; storey < storeys; storey++) Rooms.flight(d, steps, (storey - 1) * Frame.STOREY, back, Side.WEST, Frame.STOREY, Stuff.PLANKS);
		for (int storey = 0; storey < storeys; storey++) {
			int y = storey * Frame.STOREY;
			List<Rooms.Piece> pieces = new ArrayList<>(storey == 0 ? Rooms.workshop(look.kind()) : Rooms.SLEEPING);
			if (storey == 0 && storeys == 1) pieces.add(1, Rooms.BED);
			around(d, half, y, pieces, (x, z) -> storeys > 1 && z <= -half + 3);
			d.hang(0, y + 3, 0, Stuff.LANTERN);
		}
		if (half >= 5) Rooms.rug(d, -1, -1, 1, 1, 0);
	}

	/** Furniture along a round wall. */
	static void around(Drawing d, int half, int y, List<Rooms.Piece> pieces, Rooms.Kept kept) {
		int next = 0;
		for (int i = 0; i < 24 && next < pieces.size(); i++) {
			double angle = Math.PI * 2 * (i * 7 % 24) / 24 + 0.3;
			int x = (int) Math.round(Math.cos(angle) * (half - 1)), z = (int) Math.round(Math.sin(angle) * (half - 1));
			if (z > 0 && Math.abs(x) <= 2 || Math.max(Math.abs(x), Math.abs(z)) <= 1 || kept.keeps(x, z)) continue;
			Side in = Side.towards(-x, -z);
			if (!d.isFree(x, y + 1, z) || !d.isSolid(x, y, z) || !d.isSolid(x - in.dx(), y + 1, z - in.dz())) continue;
			if (pieces.get(next).place(d, x, y, z, in)) next++;
		}
	}

	/** Walls between living posts, and a roof that the forest has begun to take back. */
	static void bower(Drawing d, Look look, int width, int depth, int storeys) {
		int hx = width / 2, hz = depth / 2;
		Frame.Style style = new Frame.Style(Stuff.STONE, Stuff.PLASTER, Stuff.PLASTER, Stuff.BEAM, Stuff.TIMBER, Stuff.GLASS, false, true, 1, false);
		new Frame(d, look, style, hz, List.of(new Mass(-hx, -hz, hx, hz, storeys, Roof.HIP))).raise();
		overgrow(d, look, 3);
		door(d, hz);
		Room room = new Room(-hx + 1, -hz + 1, hx - 1, hz - 1, 0);
		for (int storey = 1; storey < storeys; storey++) Rooms.flight(d, hx - 1, (storey - 1) * Frame.STOREY, -hz + 1, Side.WEST, Frame.STOREY, Stuff.PLANKS);
		Rooms.Kept middle = (x, z) -> Math.abs(x) <= 1 && z >= -1 || storeys > 1 && (z == -hz + 1 && x >= hx - 5 || z == -hz + 2 && x == hx - 1);
		List<Rooms.Piece> work = Rooms.workshop(look.kind());
		work.getFirst().place(d, -hx + 1, 0, hz - 1, Side.EAST);
		Rooms.line(d, room, work.subList(1, work.size()), room.width() + 1, 2, middle);
		Rooms.light(d, room, 3, Stuff.LANTERN);
		if (storeys == 1) Rooms.line(d, room, List.of(Rooms.BED, Rooms.BED), room.width() + 3, 2, middle);
		for (int storey = 1; storey < storeys; storey++) {
			Room beds = new Room(room.x0(), room.z0(), room.x1(), room.z1(), storey * Frame.STOREY);
			Rooms.line(d, beds, Rooms.SLEEPING, room.width() + 3, 2, middle);
			Rooms.light(d, beds, 3, Stuff.LANTERN);
		}
	}

	/** Leaves on a part of the roof, and vines down the walls. */
	static void overgrow(Drawing d, Look look, int oneIn) {
		List<int[]> tops = new ArrayList<>();
		d.each((x, y, z, brick) -> {
			if (brick.stuff() == Stuff.ROOF && d.isFree(x, y + 1, z) && look.pick(Math.floorDiv(x, 2) * 31 + Math.floorDiv(z, 2) * 77, oneIn) == 0) tops.add(new int[] {x, y + 1, z});
		});
		for (int[] at : tops) d.set(at[0], at[1], at[2], look.pick(at[0] * 3 + at[2], 6) == 0 ? Stuff.BLOSSOM : Stuff.LEAVES);
	}
}
