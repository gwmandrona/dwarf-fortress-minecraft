package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import java.util.function.IntPredicate;

/**
 * The wall of a town: three blocks thick, with a walk along the top, towers at its corners and two at every gateway.
 * It follows the ground. Coordinates are from the middle of the town, and heights are those of the world.
 */
public final class Rampart {
	/** From the ground to the walk, and how much higher towers are. */
	static final int HEIGHT = 5, TOWER = 4;
	/** People go through below this. */
	private static final int ARCH = 4;
	private static final int CORNER = 3;

	private Rampart() {}

	@FunctionalInterface
	public interface Sink { void set(int x, int y, int z, Brick brick); }

	/**
	 * A part of one side.
	 *
	 * @param side   0 is north, 1 south, 2 west and 3 east. The first two have the corners.
	 * @param reach  from the middle to the wall
	 * @param street the middles of the gateways are this far from the middle of each side
	 */
	public static void build(Look look, int side, int from, int to, int reach, int street, int gate, boolean fallen, SurfaceHeight ground, SurfaceHeight dry, Sink sink) {
		Side out = switch (side) { case 0 -> Side.NORTH; case 1 -> Side.SOUTH; case 2 -> Side.WEST; default -> Side.EAST; };
		IntPredicate isGate = along -> Math.abs(Math.abs(along) - street) <= gate;
		boolean corners = side < 2;
		int first = from == -reach ? corners ? -reach - CORNER : -reach + CORNER + 1 : from, last = to >= reach - 1 ? corners ? reach + CORNER : reach - CORNER - 1 : to;
		for (int along = first; along <= last; along++) {
			boolean corner = Math.abs(along) >= reach - CORNER;
			int off = Math.abs(Math.abs(along) - street) - gate;
			boolean post = off >= 1 && off <= 3, tower = corner || post;
			for (int away = corner ? -CORNER : post ? -2 : -1; away <= (corner ? CORNER : post ? 2 : 1); away++) {
				int x = x(side, along, reach + away), z = z(side, along, reach + away);
				int foot = ground.at(x, z);
				if (dry.at(x, z) > foot) continue;
				if (isGate.test(along)) {
					arch(look, sink, out, ground, side, reach, street, gate, along, away, x, foot, z, fallen);
					continue;
				}
				int base = tower ? towerBase(ground, side, reach, street, gate, along, corner) : level(ground, side, reach, along);
				column(look, sink, out, along, away, x, foot, z, base, tower, corner, post ? off == 2 : false, reach, fallen);
			}
		}
	}

	private static int x(int side, int along, int reach) { return switch (side) { case 0, 1 -> along; case 2 -> -reach; default -> reach; }; }

	private static int z(int side, int along, int reach) { return switch (side) { case 0 -> -reach; case 1 -> reach; default -> along; }; }

	/** The highest ground around this place of the wall, so that it is high enough on both sides. */
	private static int level(SurfaceHeight ground, int side, int reach, int along) {
		int top = Integer.MIN_VALUE;
		for (int beside = -1; beside <= 1; beside++) for (int away = -2; away <= 2; away += 2) top = Math.max(top, ground.at(x(side, along + beside, reach + away), z(side, along + beside, reach + away)));
		return top;
	}

	/** One height for a whole tower. */
	private static int towerBase(SurfaceHeight ground, int side, int reach, int street, int gate, int along, boolean corner) {
		int sign = Integer.signum(along), middle = corner ? sign * reach : sign * (street + (Math.abs(along) > street ? gate + 2 : -gate - 2));
		return level(ground, side, reach, middle);
	}

	private static void column(Look look, Sink sink, Side out, int along, int away, int x, int foot, int z, int base, boolean tower, boolean corner, boolean middle, int reach, boolean fallen) {
		int top = base + HEIGHT + (tower ? TOWER : 0);
		int edgeAlong = corner ? CORNER - Math.abs(Math.abs(along) - reach) : 1, edgeAway = (corner ? CORNER : tower ? 2 : 1) - Math.abs(away);
		boolean outer = away == (corner ? CORNER : tower ? 2 : 1), inner = !outer && edgeAway == 0;
		boolean rim = tower && (edgeAway == 0 || corner && edgeAlong == 0 || !corner && !middle), pillar = tower ? rim && (corner ? edgeAway == 0 && edgeAlong == 0 : edgeAway == 0 && !middle) : outer && Math.floorMod(along, 6) == 0;
		int left = fallen ? foot + 1 + look.pick(500 + Math.floorDiv(along, 4) * 7 + (tower ? 1 : 0), tower ? 9 : 6) + look.pick(along * 3 + away, 2) : Integer.MAX_VALUE;
		for (int y = foot + 1; y <= top + 2; y++) {
			int up = y - foot;
			Brick brick;
			if (y <= top) {
				brick = pillar ? Brick.of(Stuff.TRIM) : up <= 2 && (outer || inner || rim) ? Brick.of(Stuff.BASE) : y == top || y == base + HEIGHT && tower && rim ? Brick.of(Stuff.TRIM)
					: Brick.of(look.pick(x * 7 + y * 5 + z * 3, 12) == 0 ? Stuff.OVERGROWN : Stuff.STONE);
				// Slits to shoot through.
				if (tower && rim && !pillar && y == base + HEIGHT + 2 && Math.floorMod(along + away, 2) == 0) brick = new Brick(Stuff.BARS, Shape.FULL, out, edgeAway == 0 ? out.dx() == 0 ? 10 : 5 : out.dx() == 0 ? 5 : 10);
			} else {
				boolean parapet = tower ? rim : outer;
				if (!parapet) continue;
				boolean tooth = pillar || Math.floorMod(along + (tower ? away : 0), 2) == 0;
				if (y == top + 2 && !tooth) continue;
				brick = y == top + 1 ? Brick.of(Stuff.STONE) : pillar ? Brick.of(tower && look.culture() == Culture.GOBLIN ? Stuff.SOUL_FIRE : Stuff.LANTERN) : Brick.of(Stuff.STONE, Shape.SLAB);
				if (y == top + 2 && pillar && !tower && Math.floorMod(along, 12) != 0) brick = Brick.of(Stuff.TRIM);
			}
			if (y > left) brick = Brick.AIR;
			else if (fallen && y == left && look.pick(x * 5 + z * 9, 2) == 0) brick = Brick.of(Stuff.RUBBLE);
			else if (fallen && look.pick(x * 11 + y * 17 + z * 5, 5) == 0 && brick.isSolid()) brick = Brick.of(Stuff.SCORCHED);
			sink.set(x, y, z, brick);
		}
	}

	/** The way through, and a room over it that joins the walks on both sides. */
	private static void arch(Look look, Sink sink, Side out, SurfaceHeight ground, int side, int reach, int street, int gate, int along, int away, int x, int foot, int z, boolean fallen) {
		int sign = Integer.signum(along), across = Math.abs(along) - street, base = Integer.MIN_VALUE;
		for (int at = -gate - 1; at <= gate + 1; at++) base = Math.max(base, level(ground, side, reach, sign * (street + at)));
		int top = base + HEIGHT + 1;
		for (int y = base + ARCH; y <= top + 2; y++) {
			if (y <= foot + ARCH - 1) continue;
			Brick brick;
			if (y == base + ARCH) {
				if (Math.abs(across) != gate) continue;
				Side to = side < 2 ? sign * across > 0 ? Side.EAST : Side.WEST : sign * across > 0 ? Side.SOUTH : Side.NORTH;
				brick = Brick.of(Stuff.TRIM, Shape.ARCH, to);
			} else if (y <= top) brick = Brick.of(y == top || Math.abs(away) == 1 && across == 0 ? Stuff.TRIM : Stuff.STONE);
			else if (away == 0) continue;
			else if (y == top + 1) brick = Brick.of(Stuff.STONE);
			else if ((across & 1) != 0) continue;
			else brick = Brick.of(Stuff.STONE, Shape.SLAB);
			if (across == 0 && Math.abs(away) == 1 && y == base + HEIGHT) brick = Brick.of(Stuff.CARVED);
			sink.set(x, y, z, fallen ? Brick.AIR : brick);
		}
	}
}
