package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.dungeon.Dungeon;
import io.github.gwmandrona.dfworlds.dungeon.Make;
import io.github.gwmandrona.dfworlds.dungeon.Room;
import io.github.gwmandrona.dfworlds.dungeon.Room.Form;
import io.github.gwmandrona.dfworlds.dungeon.Shaft;
import io.github.gwmandrona.dfworlds.dungeon.Spot;
import io.github.gwmandrona.dfworlds.dungeon.Way;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Draws what lies below a tomb, a lair or a place older than history. Everything is lined with stone, so that no water or cavern breaks in. */
public final class Delve {
	/** From the middle and the floor of the building above. */
	public record Carving(Drawing drawing, List<Spot> spots) {}

	private record Cell(int x, int y, int z) {}

	private final Dungeon dungeon;
	private final Look look;
	private final boolean built;
	private final Drawing d = new Drawing();
	private final List<Spot> spots = new ArrayList<>();
	/** Where people walk through a door. Nothing stands there. */
	private final Set<Cell> kept = new HashSet<>();
	private Room room;
	private int number, salt, tablets, levers, traps;

	private Delve(Dungeon dungeon, Look look) {
		this.dungeon = dungeon;
		this.look = look;
		built = dungeon.make().isBuilt();
	}

	public static Carving draw(Dungeon dungeon, Look look) {
		Delve delve = new Delve(dungeon, look);
		delve.draw();
		return new Carving(delve.d.finish(), List.copyOf(delve.spots));
	}

	private void draw() {
		for (Room each : dungeon.rooms()) hollow(each);
		shaft();
		for (Way way : dungeon.ways()) passage(way);
		for (number = 0; number < dungeon.rooms().size(); number++) {
			room = dungeon.rooms().get(number);
			salt = 1000 * (number + 1);
			furnish();
		}
		for (Way way : dungeon.ways()) close(way);
		spot(Spot.Kind.WARNING, 2, 1, 2, Side.SOUTH, 0, dungeon.warning());
	}

	// --- Walls --------------------------------------------------------------------------------------------------------

	private int pick(int x, int y, int z, int ways) { return look.pick(dungeon.seed() + x * 31 + y * 1009 + z * 7919, ways); }

	private int luck(int ways) { return look.pick(dungeon.seed() + salt++, ways); }

	/** Stone after so many years below the ground. */
	private Stuff aged(int x, int y, int z, Stuff stuff) {
		int luck = pick(x, y, z, 12);
		if (!built) return luck < 2 ? Stuff.OVERGROWN : luck < 4 ? Stuff.EARTH : luck == 4 ? Stuff.BASE : Stuff.RUBBLE;
		return luck == 0 ? Stuff.OVERGROWN : luck == 1 ? Stuff.RUBBLE : stuff;
	}

	private void wall(int x, int y, int z, Stuff stuff) { if (d.get(x, y, z) == null) d.set(x, y, z, aged(x, y, z, stuff)); }

	/** The room without anything in it. */
	private void hollow(Room r) {
		for (int a = -r.across() - 1; a <= r.across() + 1; a++) {
			for (int f = -r.along() - 1; f <= r.along() + 1; f++) {
				int x = r.atX(a, f), z = r.atZ(a, f), top = r.y() + r.height();
				if (r.isInside(a, f)) {
					d.set(x, r.y(), z, floor(r, a, f, x, z));
					// Rough ceilings hang low near the walls.
					int low = r.form() == Form.ROUGH ? Math.min(r.height() - 3, (int) (2.6 * (square(a / (r.across() + 0.5)) + square(f / (r.along() + 0.5)))) + pick(x, 5, z, 4) / 3) : 0;
					for (int y = r.y() + 1; y <= top; y++) {
						if (y > top - low) d.set(x, y, z, aged(x, y, z, Stuff.STONE));
						else d.set(x, y, z, Stuff.AIR);
					}
					d.set(x, top + 1, z, aged(x, top + 1, z, Stuff.STONE));
					d.set(x, r.y() - 1, z, aged(x, r.y() - 1, z, Stuff.BASE));
				} else if (isEdge(r, a, f)) {
					for (int y = r.y() - 1; y <= top + 1; y++) {
						int up = y - r.y();
						d.set(x, y, z, aged(x, y, z, up == 1 || up == r.height() ? Stuff.TRIM : Stuff.STONE));
					}
				}
			}
		}
		if (built && r.form() != Form.ROUND && r.height() >= 5) vault(r);
	}

	private static double square(double number) { return number * number; }

	private static boolean isEdge(Room r, int a, int f) {
		for (int da = -1; da <= 1; da++) for (int df = -1; df <= 1; df++) if (r.isInside(a + da, f + df)) return true;
		return false;
	}

	private Stuff floor(Room r, int a, int f, int x, int z) {
		if (!built) return pick(x, 2, z, 3) == 0 ? Stuff.EARTH : Stuff.RUBBLE;
		boolean rim = Math.abs(a) == r.across() || Math.abs(f) == r.along();
		return switch (r.role()) {
			case LABYRINTH -> aged(x, 3, z, Stuff.STONE);
			case MASTER, NAVE -> Math.abs(a) <= 1 ? Stuff.TRIM : rim ? Stuff.CARVED : (a + f & 1) == 0 ? Stuff.STONE : aged(x, 3, z, Stuff.BASE);
			case STEPS -> Stuff.STONE;
			default -> rim ? Stuff.TRIM : (a + f & 1) == 0 ? Stuff.STONE : aged(x, 3, z, Stuff.STONE);
		};
	}

	/** The highest layer is narrower than the rest, and curves in. */
	private void vault(Room r) {
		int y = r.y() + r.height();
		for (int a = -r.across(); a <= r.across(); a++) for (int side = -1; side <= 1; side += 2) d.set(r.atX(a, side * r.along()), y, r.atZ(a, side * r.along()), Stuff.TRIM, Shape.ARCH, side > 0 ? r.way() : r.way().opposite());
		for (int f = -r.along() + 1; f < r.along(); f++) for (int side = -1; side <= 1; side += 2) d.set(r.atX(side * r.across(), f), y, r.atZ(side * r.across(), f), Stuff.TRIM, Shape.ARCH, side > 0 ? r.right() : r.right().opposite());
	}

	// --- Ways ---------------------------------------------------------------------------------------------------------

	private void shaft() {
		Shaft shaft = dungeon.shaft();
		// The flight, which begins in the floor of the building.
		for (int step = 0; step < Shaft.FLIGHT; step++) {
			int z = Shaft.FIRST - step, y = -step;
			for (int x = -1; x <= 1; x++) {
				d.set(x, y, z, Stuff.STONE, Shape.STAIR, Side.SOUTH);
				wall(x, y - 1, z, Stuff.BASE);
				for (int up = 1; up <= 4 && y + up <= 0; up++) d.set(x, y + up, z, Stuff.AIR);
				if (y + 5 <= -1) wall(x, y + 5, z, Stuff.STONE);
			}
			for (int side = -2; side <= 2; side += 4) for (int up = -1; up <= 5; up++) if (y + up < 0) wall(side, y + up, z, Stuff.STONE);
		}
		int top = -Shaft.FLIGHT, bottom = -shaft.depth(), reach = Shaft.HALF + 1, middle = -Shaft.MIDDLE;
		for (int x = -reach; x <= reach; x++) {
			for (int z = -reach; z <= reach; z++) {
				boolean edge = Math.max(Math.abs(x), Math.abs(z)) == reach, pillar = Math.max(Math.abs(x), Math.abs(z)) <= 1;
				for (int y = bottom - 1; y <= top + 5; y++) {
					if (edge || pillar || y == top + 5 || y <= bottom) d.set(x, y, middle + z, aged(x, y, middle + z, pillar && Math.floorMod(y, 4) == 0 ? Stuff.CARVED : Stuff.STONE));
					else d.set(x, y, middle + z, Stuff.AIR);
				}
			}
		}
		// Down each side of the pillar in turn: the first is the east. Corners are level.
		ledge(-1, 1, Shaft.HALF, top, middle);
		ledge(2, 3, Shaft.HALF, top, middle);
		Side[] ways = {Side.NORTH, Side.WEST, Side.SOUTH, Side.EAST};
		int y = top;
		for (int side = 0; side < shaft.sides(); side++) {
			Side way = ways[side % 4], out = Room.right(way);
			for (int along = -1; along <= 1; along++) {
				int step = along + 1;
				for (int wide = 2; wide <= Shaft.HALF; wide++) {
					int x = way.dx() * along + out.dx() * wide, z = way.dz() * along + out.dz() * wide;
					if (step < shaft.steps()) d.set(x, y - step, middle + z, Stuff.STONE, Shape.STAIR, way.opposite());
					else d.set(x, y - shaft.steps(), middle + z, Stuff.STONE);
				}
			}
			y -= shaft.steps();
			for (int along = 2; along <= Shaft.HALF; along++) for (int wide = 2; wide <= Shaft.HALF; wide++) d.set(way.dx() * along + out.dx() * wide, y, middle + way.dz() * along + out.dz() * wide, Stuff.STONE);
			// A light in the pillar at every turn.
			d.set(out.dx() + way.dx(), y + 2, middle + out.dz() + way.dz(), Stuff.GLOW);
		}
		// The doors: one from the flight, one to the first room.
		for (int x = -1; x <= 1; x++) {
			for (int z = middle + Shaft.HALF; z <= middle + reach + 1; z++) {
				d.set(x, top, z, Stuff.STONE);
				for (int up = 1; up <= 3; up++) d.set(x, top + up, z, Stuff.AIR);
			}
			d.set(x, bottom, middle - reach, Stuff.STONE);
			for (int up = 1; up <= 3; up++) d.set(x, bottom + up, middle - reach, Stuff.AIR);
		}
		for (int x = -2; x <= 2; x++) for (int up = -1; up <= 6; up++) wall(x, top + up, middle + reach + 1, Stuff.STONE);
	}

	private void ledge(int x0, int x1, int z1, int y, int middle) { for (int x = x0; x <= x1; x++) for (int z = 2; z <= z1; z++) d.set(x, y, middle + z, Stuff.STONE); }

	private void passage(Way way) {
		for (int step = 0; step < way.length(); step++) {
			int floor = way.floor(step);
			for (int a = -1; a <= 1; a++) {
				int x = way.atX(step, a), z = way.atZ(step, a);
				if (way.isStair(step)) d.set(x, floor, z, built ? Stuff.STONE : Stuff.RUBBLE, Shape.STAIR, way.side().opposite());
				else d.set(x, floor, z, built ? a == 0 ? Stuff.TRIM : Stuff.STONE : Stuff.RUBBLE);
				for (int up = 1; up <= 3; up++) d.set(x, floor + up, z, Stuff.AIR);
				wall(x, floor - 1, z, Stuff.BASE);
				wall(x, floor + 4, z, Stuff.STONE);
			}
			for (int side = -2; side <= 2; side += 4) for (int up = -1; up <= 4; up++) wall(way.atX(step, side), floor + up, way.atZ(step, side), up == 1 ? Stuff.TRIM : Stuff.STONE);
			// The next step is lower, so there is a gap above it.
			if (step + 1 < way.length() && way.floor(step + 1) < floor) for (int a = -1; a <= 1; a++) wall(way.atX(step + 1, a), floor + 4, way.atZ(step + 1, a), Stuff.STONE);
		}
		if (built && way.length() > 6) d.set(way.atX(way.length() / 2, 0), way.floor(way.length() / 2) + 4, way.atZ(way.length() / 2, 0), Stuff.GLOW);
		// Into round rooms, whose walls are farther in than the door is wide.
		if (way.from() >= 0) inwards(way.atX(0, 0), way.y(), way.atZ(0, 0), way.side().opposite());
		inwards(way.atX(way.length() - 1, 0), way.y() - way.drop(), way.atZ(way.length() - 1, 0), way.side());
	}

	private void inwards(int x, int y, int z, Side side) {
		Side right = Room.right(side);
		for (int in = 1; in <= 3; in++) {
			for (int a = -1; a <= 1; a++) {
				int atX = x + side.dx() * in + right.dx() * a, atZ = z + side.dz() * in + right.dz() * a;
				kept.add(new Cell(atX, y, atZ));
				if (d.get(atX, y, atZ) == null || !d.isSolid(atX, y, atZ)) d.set(atX, y, atZ, built ? Stuff.STONE : Stuff.RUBBLE);
				for (int up = 1; up <= 3; up++) d.set(atX, y + up, atZ, Stuff.AIR);
			}
		}
	}

	/** Gates and false walls, once everything else is there. */
	private void close(Way way) {
		if (way.door() == Way.Door.OPEN) return;
		boolean hidden = way.door() == Way.Door.HIDDEN;
		int step = hidden ? 0 : way.length() - 1, floor = way.floor(step);
		Spot.Kind kind = hidden ? Spot.Kind.CRACK : way.door() == Way.Door.RIDDLE ? Spot.Kind.RIDDLE_BAR : Spot.Kind.MASTER_BAR;
		for (int a = -1; a <= 1; a++) {
			for (int up = 1; up <= 3; up++) {
				int x = way.atX(step, a), y = floor + up, z = way.atZ(step, a);
				d.set(x, y, z, hidden ? (a + up & 1) == 0 ? Stuff.OVERGROWN : Stuff.RUBBLE : Stuff.BARS);
				spots.add(new Spot(kind, x, y, z, way.side(), way.to(), ""));
			}
		}
	}

	// --- What is in the rooms -----------------------------------------------------------------------------------------

	private int x(int a, int f) { return room.atX(a, f); }

	private int z(int a, int f) { return room.atZ(a, f); }

	private boolean isKept(int a, int f) { return kept.contains(new Cell(x(a, f), room.y(), z(a, f))); }

	private boolean isFree(int a, int f) { return room.isInside(a, f) && !isKept(a, f) && d.get(x(a, f), room.y() + 1, z(a, f)) != null && d.isFree(x(a, f), room.y() + 1, z(a, f)) && d.isSolid(x(a, f), room.y(), z(a, f)); }

	private void put(int a, int up, int f, Brick brick) { d.set(x(a, f), room.y() + up, z(a, f), brick); }

	private void put(int a, int up, int f, Stuff stuff) { put(a, up, f, Brick.of(stuff)); }

	private boolean stand(int a, int f, Brick brick) {
		if (!isFree(a, f) || taken(a, f)) return false;
		put(a, 1, f, brick);
		return true;
	}

	private void hang(int a, int up, int f, Stuff lamp) { if (room.isInside(a, f)) d.hang(x(a, f), room.y() + up, z(a, f), lamp); }

	private void spot(Spot.Kind kind, int x, int y, int z, Side side, int which, String text) { spots.add(new Spot(kind, x, y, z, side, which, text)); }

	private void spot(Spot.Kind kind, int a, int up, int f, Side side, int which) { spot(kind, x(a, f), room.y() + up, z(a, f), side, which, ""); }

	private void pillar(int a, int f) {
		if (isKept(a, f) || !room.isInside(a, f)) return;
		for (int up = 1; up <= room.height(); up++) put(a, up, f, up == 1 || up == room.height() ? Stuff.CARVED : Stuff.TRIM);
	}

	/** A carved stone in the wall, at the height of the eyes. The side says which wall: 1 is on the right. */
	private boolean tablet(int side, int f, String text) {
		int a = side * (room.across() + 1), x = x(a, f), z = z(a, f);
		if (isKept(side * room.across(), f) || !d.isSolid(x, room.y() + 2, z) || d.stuff(x, room.y() + 2, z) == Stuff.CARVED || !d.isFree(x(side * room.across(), f), room.y() + 2, z(side * room.across(), f))) return false;
		d.set(x, room.y() + 2, z, Stuff.CARVED);
		if (stand(side * room.across(), f - 1, Brick.of(Stuff.CANDLE))) tablets++;
		spot(Spot.Kind.TABLET, x, room.y() + 2, z, side > 0 ? room.right().opposite() : room.right(), number, text);
		return true;
	}

	/** The same wherever there is a wall without a door, near the middle first. */
	private void tablet(String text) {
		for (int f = 0; f < room.along(); f++) for (int way = -1; way <= 1; way += 2) for (int side = -1; side <= 1; side += 2) if (tablet(side, way * f, text)) return;
	}

	private Side toLeft() { return room.right().opposite(); }

	private Side back() { return room.way().opposite(); }

	private void furnish() {
		switch (room.role()) {
			case FOYER -> foyer();
			case GALLERY -> gallery();
			case NAVE -> nave();
			case CRYPT -> crypt();
			case TRAPS -> traps();
			case STEPS -> steps();
			case RIDDLE -> riddle();
			case GUARDS -> guards();
			case SHRINE -> shrine();
			case STORE -> store();
			case SECRET -> secret();
			case LABYRINTH -> labyrinth();
			case LARDER -> larder();
			case MASTER -> master();
			case HOARD -> hoard();
		}
		litter();
	}

	/** Cobwebs, rubble and those who came before. */
	private void litter() {
		int count = room.role() == Room.Role.LABYRINTH ? 26 : room.across() * room.along() / 7;
		for (int i = 0; i < count; i++) {
			int a = luck(2 * room.across() + 1) - room.across(), f = luck(2 * room.along() + 1) - room.along(), kind = luck(8);
			if (!isFree(a, f) || taken(a, f)) continue;
			boolean corner = !isFree(a - 1, f) || !isFree(a + 1, f);
			switch (kind) {
				case 0, 1 -> { if (corner) put(a, 1, f, Stuff.COBWEB); }
				case 2 -> put(a, 1, f, Brick.of(Stuff.SKULL, Side.UP));
				case 3 -> { if (corner) put(a, 1, f, Brick.of(Stuff.BONE, room.way())); }
				case 4 -> { if (corner) put(a, 1, f, Brick.of(Stuff.STONE, Shape.SLAB)); }
				default -> { }
			}
		}
	}

	/** True where something will be that the game puts there. */
	private boolean taken(int a, int f) {
		int x = x(a, f), z = z(a, f);
		return spots.stream().anyMatch(s -> s.x() == x && s.z() == z && Math.abs(s.y() - room.y()) <= 2);
	}

	private void foyer() {
		if (!built) {
			for (int side = -1; side <= 1; side += 2) stand(side * 3, 1, Brick.of(Stuff.BONE, Side.UP));
			stand(2, -3, Brick.of(Stuff.SKULL, Side.UP));
			hang(0, room.height() - 1, 0, Stuff.LANTERN);
			tablet(dungeon.walls().getFirst());
			return;
		}
		for (int a = -2; a <= 2; a += 4) for (int f = -2; f <= 2; f += 4) pillar(a, f);
		hang(0, 4, 0, Stuff.LANTERN);
		for (int side = -1; side <= 1; side += 2) {
			stand(side * 4, 4, Brick.of(Stuff.POT, back()));
			stand(side * 4, -4, Brick.of(Stuff.POT, room.way()));
		}
		tablet(dungeon.walls().getFirst());
	}

	private void gallery() {
		int next = 1;
		List<String> walls = dungeon.walls();
		for (int f = -5; f <= 5; f += 5) {
			for (int side = -1; side <= 1; side += 2) if (next < walls.size() && tablet(side, f, walls.get(next))) next++;
		}
		for (int f = -7; f <= 7; f += 7) for (int side = -1; side <= 1; side += 2) {
			if (isFree(side * 3, f)) for (int up = 1; up <= room.height() - 1; up++) put(side * 3, up, f, up == 1 ? Stuff.CARVED : Stuff.TRIM);
		}
		hang(0, 4, -4, Stuff.LANTERN);
		hang(0, 4, 4, Stuff.LANTERN);
	}

	private void nave() {
		for (int f = -room.along() + 2; f <= room.along() - 2; f += 5) for (int side = -1; side <= 1; side += 2) pillar(side * 3, f);
		for (int f = -room.along() + 4; f <= room.along() - 3; f += 5) hang(0, 5, f, f < 0 ? Stuff.LANTERN : Stuff.SOUL_LANTERN);
		for (int f = -2; f <= 2; f += 4) stand(0, f, Brick.of(Stuff.CANDLE));
	}

	/** A stone coffin that is as long as a person. */
	private void coffin(int a, int f) {
		for (int along = 0; along <= 1; along++) {
			put(a, 1, f + along, Stuff.GRAVE);
			put(a, 2, f + along, Brick.of(Stuff.TRIM, Shape.SLAB));
		}
	}

	private void crypt() {
		coffin(0, 1);
		String grave = dungeon.graves().get(number);
		int x = x(0, room.along() + 1), z = z(0, room.along() + 1);
		d.set(x, room.y() + 2, z, Stuff.CARVED);
		spot(Spot.Kind.TABLET, x, room.y() + 2, z, back(), number, grave);
		stand(-1, 3, Brick.of(Stuff.CANDLE));
		stand(1, 3, Brick.of(Stuff.CANDLE));
		for (int side = -1; side <= 1; side += 2) stand(side * 3, 3, Brick.of(Stuff.POT, back()));
		spot(Spot.Kind.GIFTS, 2, 1, 0, toLeft(), number);
		spot(Spot.Kind.SLEEPER, -2, 1, 1, back(), number);
		hang(0, 3, -1, Stuff.SOUL_LANTERN);
	}

	/** A narrow hall. Whoever looks where they step comes through without a scratch. */
	private void traps() {
		boolean second = traps > 0;
		int[] rows = {-5, -2, 1, 4};
		for (int i = 0; i < rows.length; i++) {
			int f = rows[i], kind = (i + luck(2) + (second ? 1 : 0)) % 3, free = luck(5) - 2;
			if (f > room.along() - 2) continue;
			if (kind == 2) {
				int side = luck(2) * 2 - 1;
				int x = x(side * (room.across() + 1), f), z = z(side * (room.across() + 1), f);
				if (isKept(side * room.across(), f)) continue;
				d.set(x, room.y() + 1, z, Stuff.CARVED);
				spot(Spot.Kind.DART, x, room.y() + 1, z, side > 0 ? toLeft() : room.right(), traps++, "");
				continue;
			}
			// One stone of each row is safe.
			for (int a = -room.across(); a <= room.across(); a++) {
				if (a == free || isKept(a, f)) continue;
				spot(kind == 0 ? Spot.Kind.STONE_TRAP : Spot.Kind.WEAPON_TRAP, a, 0, f, room.way(), traps++);
			}
		}
		hang(0, 3, -7, Stuff.LANTERN);
		hang(0, 3, 6, Stuff.SOUL_LANTERN);
		tablet("Those who built this walked it every day. Look where the floor is worn.");
	}

	private static final int PIT = 5;

	/** Carved stones hold, and the others break over a pit with a ladder back up. */
	private void steps() {
		int y = room.y(), last = room.along() - 3, a0 = 0;
		Set<Cell> safe = new HashSet<>();
		for (int f = -last; f <= last; f++) {
			safe.add(new Cell(a0, 0, f));
			if (f < last) {
				int to = Math.clamp(a0 + luck(3) * (luck(2) * 2 - 1), -room.across() + 1, room.across() - 1);
				for (int a = Math.min(a0, to); a <= Math.max(a0, to); a++) safe.add(new Cell(a, 0, f));
				a0 = to;
			}
		}
		for (int a = -room.across() - 1; a <= room.across() + 1; a++) {
			for (int f = -last - 1; f <= last + 1; f++) {
				boolean inside = Math.abs(a) <= room.across() && Math.abs(f) <= last;
				for (int down = 1; down <= PIT; down++) put(a, -down, f, inside && down < PIT ? Stuff.AIR : aged(a, down, f, Stuff.BASE));
				if (!inside) continue;
				boolean holds = safe.contains(new Cell(a, 0, f));
				put(a, 0, f, holds ? Stuff.CARVED : Stuff.STONE);
				if (!holds) spot(Spot.Kind.FALSE_FLOOR, a, 0, f, room.way(), 0);
				if (luck(9) == 0) put(a, 1 - PIT, f, luck(2) == 0 ? Brick.of(Stuff.BONE, room.way()) : Brick.of(Stuff.SKULL, Side.UP));
			}
		}
		// The way back up is where one came from.
		int a = room.across();
		for (int up = 1 - PIT; up <= 0; up++) put(a, up, -last, Brick.of(Stuff.LADDER, room.way()));
		spots.removeIf(s -> s.kind() == Spot.Kind.FALSE_FLOOR && s.x() == x(a, -last) && s.z() == z(a, -last) && s.y() == y);
		tablet("Step where the masons left their mark.");
		hang(0, 5, -room.along() + 2, Stuff.LANTERN);
		hang(0, 5, 0, Stuff.SOUL_LANTERN);
		hang(0, 5, room.along() - 2, Stuff.SOUL_LANTERN);
	}

	private void riddle() {
		if (dungeon.riddle() == null) return;
		List<String> answers = dungeon.riddle().answers();
		int n = answers.size(), wall = room.along() + 1;
		// On the wall in front, unless a door is there. Then beside the entrance and on the sides.
		int next = 0;
		int[][] places = {{-4, 1}, {-2, 1}, {0, 1}, {2, 1}, {4, 1}, {-3, 1}, {3, 1}, {-1, 1}, {1, 1}};
		List<int[]> free = new ArrayList<>();
		for (int[] place : places) {
			boolean apart = free.stream().allMatch(o -> Math.abs(o[0] - place[0]) >= 2);
			if (apart && !isKept(place[0], room.along()) && d.isSolid(x(place[0], wall), room.y() + 2, z(place[0], wall)) && d.isSolid(x(place[0], wall), room.y() + 3, z(place[0], wall))) free.add(place);
		}
		free.sort((p, q) -> Integer.compare(p[0], q[0]));
		for (int i = 0; i < Math.min(n, free.size()); i++) {
			int a = free.get(i)[0];
			d.set(x(a, wall), room.y() + 1, z(a, wall), Stuff.CARVED).set(x(a, wall), room.y() + 2, z(a, wall), Stuff.TRIM).set(x(a, wall), room.y() + 3, z(a, wall), Stuff.TRIM);
			spot(Spot.Kind.LEVER, x(a, room.along()), room.y() + 2, z(a, room.along()), back(), next, answers.get(next));
			next++;
		}
		for (int side = -1; next < n && side <= 1; side += 2) {
			for (int f = 3; next < n && f >= -3; f -= 2) {
				int a = side * room.across(), out = side * (room.across() + 1);
				if (isKept(a, f) || !d.isSolid(x(out, f), room.y() + 2, z(out, f)) || !d.isSolid(x(out, f), room.y() + 3, z(out, f))) continue;
				spot(Spot.Kind.LEVER, x(a, f), room.y() + 2, z(a, f), side > 0 ? toLeft() : room.right(), next, answers.get(next));
				next++;
			}
		}
		levers = next;
		// The question on a stone in the middle.
		put(0, 1, 0, Stuff.TRIM);
		put(0, 2, 0, Stuff.CARVED);
		spot(Spot.Kind.TABLET, x(0, 0), room.y() + 2, z(0, 0), back(), number, dungeon.riddle().question());
		for (int side = -1; side <= 1; side += 2) stand(side, 0, Brick.of(Stuff.CANDLE));
		hang(0, 5, 0, Stuff.LANTERN);
		spot(Spot.Kind.GUARD, -3, 1, -3, room.way(), number);
		spot(Spot.Kind.GUARD, 3, 1, -3, room.way(), number);
	}

	private void guards() {
		if (room.form() == Form.PILLARS) for (int a = -3; a <= 3; a += 6) for (int f = -2; f <= 2; f += 4) pillar(a, f);
		int count = Math.min(2 + dungeon.danger() / 2, 4);
		int[][] posts = {{-5, 3}, {5, 3}, {-5, -3}, {5, -3}};
		for (int i = 0; i < count; i++) {
			int a = posts[i][0], f = posts[i][1];
			if (isKept(a, f)) a = a > 0 ? 2 : -2;
			spot(Spot.Kind.GUARD, a, 1, f, a > 0 ? toLeft() : room.right(), number);
		}
		for (int side = -1; side <= 1; side += 2) {
			if (d.isSolid(x(side * 7, 0), room.y() + 3, z(side * 7, 0)) && isFree(side * 6, 0)) put(side * 6, 3, 0, Brick.of(Stuff.BANNER, side > 0 ? toLeft() : room.right()));
			stand(side * 5, 5, Brick.of(Stuff.BARREL, back()));
			stand(side * 4, -5, Brick.of(Stuff.GRINDSTONE, room.way()));
		}
		hang(0, 5, 0, Stuff.SOUL_LANTERN);
		hang(-4, 5, 0, Stuff.LANTERN);
		hang(4, 5, 0, Stuff.LANTERN);
	}

	private void shrine() {
		for (int a = -1; a <= 1; a++) put(a, 1, 2, Brick.of(Stuff.TRIM, Shape.SLAB));
		put(0, 1, 2, Stuff.ALTAR);
		put(0, 2, 2, Stuff.CANDLE);
		for (int side = -1; side <= 1; side += 2) {
			pillar(side * 4, 2);
			pillar(side * 4, -2);
			stand(side * 2, 2, Brick.of(Stuff.SOUL_FIRE));
		}
		put(0, 1, 0, Brick.of(Stuff.COLORS, Shape.CARPET));
		if (dungeon.walls().size() > 1) {
			put(0, 1, 3, Stuff.TRIM);
			put(0, 2, 3, Stuff.CARVED);
			put(0, 3, 3, Brick.of(Stuff.SKULL, Side.UP));
			spot(Spot.Kind.TABLET, x(0, 3), room.y() + 2, z(0, 3), back(), number, dungeon.walls().get(1));
		}
		hang(0, 5, -2, Stuff.SOUL_LANTERN);
	}

	private void store() {
		int wide = room.across() - (built ? 0 : 1), far = room.along() - (built ? 0 : 1);
		for (int side = -1; side <= 1; side += 2) {
			stand(side * wide, far - (built ? 0 : 1), Brick.of(Stuff.BARREL, back()));
			stand(side * wide, 0, Brick.of(built ? Stuff.POT : Stuff.BONE, side > 0 ? toLeft() : room.right()));
		}
		spot(Spot.Kind.CACHE, 0, 1, far, back(), number);
		hang(0, 3, 0, Stuff.LANTERN);
	}

	private void secret() {
		spot(Spot.Kind.SECRET_CACHE, 0, 1, room.along(), back(), number);
		stand(-2, 2, Brick.of(Stuff.CANDLE));
		stand(2, 2, Brick.of(Stuff.SKULL, Side.UP));
		stand(1, 2, Brick.of(Stuff.GOLD, Shape.FULL));
	}

	private void larder() {
		spot(Spot.Kind.CACHE, -2, 1, 2, room.way(), number);
		for (int i = 0; i < 14; i++) {
			int a = luck(2 * room.across() - 1) - room.across() + 1, f = luck(2 * room.along() - 1) - room.along() + 1;
			stand(a, f, i % 3 == 0 ? Brick.of(Stuff.SKULL, Side.UP) : Brick.of(Stuff.BONE, i % 2 == 0 ? room.way() : room.right()));
		}
		String last = dungeon.victims().isEmpty() ? null : dungeon.victims().get(Math.min(tablets, dungeon.victims().size() - 1));
		// Somebody had time to scratch it into the rock.
		if (last != null) tablet(last);
		hang(0, 3, 0, Stuff.LANTERN);
	}

	private void master() {
		boolean tomb = dungeon.make() == Make.TOMB;
		if (!built) {
			for (int side = -1; side <= 1; side += 2) for (int f = -3; f <= 3; f += 6) {
				int a = side * (room.across() - 3);
				if (!isFree(a, f)) continue;
				for (int up = 1; up <= room.height() && d.isFree(x(a, f), room.y() + up, z(a, f)); up++) put(a, up, f, aged(a, up, f, Stuff.STONE));
			}
			for (int i = 0; i < 18; i++) {
				int a = luck(2 * room.across() - 3) - room.across() + 2, f = luck(2 * room.along() - 3) - room.along() + 2;
				if (Math.abs(a) > 3 || Math.abs(f) > 3) stand(a, f, i % 4 == 0 ? Brick.of(Stuff.SKULL, Side.UP) : Brick.of(Stuff.BONE, i % 2 == 0 ? room.way() : room.right()));
			}
			for (int a = -6; a <= 6; a += 6) hang(a, 5, a == 0 ? 0 : 1, Stuff.LANTERN);
			spot(Spot.Kind.MASTER, 0, 1, 1, back(), number);
			return;
		}
		for (int side = -1; side <= 1; side += 2) for (int f = -7; f <= 5; f += 4) pillar(side * 6, f);
		// A platform before the far wall. A door in that wall has its own steps.
		int far = room.along();
		if (!isKept(0, far)) {
			for (int a = -3; a <= 3; a++) for (int f = far - 3; f <= far; f++) {
				if (isKept(a, f)) continue;
				put(a, 1, f, f == far - 3 ? Brick.of(Stuff.TRIM, Shape.STAIR, room.way()) : Brick.of(Stuff.STONE));
			}
			if (tomb) {
				for (int a = -1; a <= 1; a++) {
					put(a, 2, far - 1, Stuff.GRAVE);
					put(a, 3, far - 1, Brick.of(Stuff.TRIM, Shape.SLAB));
				}
			} else {
				put(0, 2, far, Stuff.CARVED);
				put(0, 2, far - 1, Brick.of(Stuff.TRIM, Shape.STAIR, room.way()));
				put(0, 3, far, Stuff.CARVED);
				for (int side = -1; side <= 1; side += 2) put(side, 2, far - 1, Brick.of(Stuff.TRIM, Shape.WALL));
			}
			for (int side = -1; side <= 1; side += 2) {
				put(side * 3, 2, far, Stuff.TRIM);
				put(side * 3, 3, far, Stuff.SOUL_FIRE);
			}
		} else if (tomb) coffin(4, 0);
		String grave = dungeon.graves().get(number);
		if (!grave.isEmpty()) tablet(grave);
		for (int f = -6; f <= 6; f += 6) for (int a = -3; a <= 3; a += 6) hang(a, 6, f, f == 0 ? Stuff.LANTERN : Stuff.SOUL_LANTERN);
		for (int side = -1; side <= 1; side += 2) for (int f = -5; f <= 3; f += 8) {
			if (d.isSolid(x(side * 10, f), room.y() + 5, z(side * 10, f)) && !isKept(side * 9, f)) put(side * 9, 5, f, Brick.of(Stuff.BANNER, side > 0 ? toLeft() : room.right()));
		}
		// Fires that somebody keeps burning, or something.
		for (int side = -1; side <= 1; side += 2) for (int f = -7; f <= 7; f += 7) {
			if (!isFree(side * 7, f) || !isFree(side * 7, f + 1) || !isFree(side * 7, f - 1)) continue;
			put(side * 7, 1, f, Stuff.CARVED);
			put(side * 7, 2, f, Stuff.CAMPFIRE);
		}
		spot(Spot.Kind.MASTER, 0, 1, 2, back(), number);
		if (dungeon.danger() >= 4) {
			spot(Spot.Kind.GUARD, -4, 1, 0, back(), number);
			spot(Spot.Kind.GUARD, 4, 1, 0, back(), number);
		}
	}

	private void hoard() {
		int far = room.along() - (built ? 0 : 1);
		spot(Spot.Kind.HOARD, 0, 1, far - 1, back(), number);
		for (int side = -1; side <= 1; side += 2) {
			stand(side, far - 1, Brick.of(Stuff.GOLD));
			stand(side * 2, far - 1, Brick.of(Stuff.POT, back()));
			stand(side * 3, 0, Brick.of(Stuff.POT, side > 0 ? toLeft() : room.right()));
			stand(side * 3, far - 1, Brick.of(Stuff.CANDLE));
		}
		hang(0, 3, 0, Stuff.LANTERN);
	}

	/** Walls between ways that all meet somewhere, up to the ceiling. */
	private void labyrinth() {
		int half = room.across(), cells = (2 * half + 1) / 3, turn = 0;
		boolean[][] right = new boolean[cells][cells], ahead = new boolean[cells][cells], seen = new boolean[cells][cells];
		Deque<int[]> way = new ArrayDeque<>();
		way.push(new int[] {cells / 2, 0});
		seen[cells / 2][0] = true;
		while (!way.isEmpty()) {
			int[] at = way.peek();
			List<int[]> next = new ArrayList<>();
			for (int[] to : new int[][] {{at[0] + 1, at[1]}, {at[0] - 1, at[1]}, {at[0], at[1] + 1}, {at[0], at[1] - 1}}) {
				if (to[0] >= 0 && to[1] >= 0 && to[0] < cells && to[1] < cells && !seen[to[0]][to[1]]) next.add(to);
			}
			if (next.isEmpty()) {
				// Now and then a dead end has a second way out.
				if (luck(9) == 0 && at[0] + 1 < cells) right[at[0]][at[1]] = true;
				way.pop();
				continue;
			}
			int[] to = next.get(luck(next.size()));
			seen[to[0]][to[1]] = true;
			if (to[0] != at[0]) right[Math.min(to[0], at[0])][at[1]] = true;
			else ahead[at[0]][Math.min(to[1], at[1])] = true;
			way.push(to);
		}
		for (int a = -half; a <= half; a++) {
			for (int f = -half; f <= half; f++) {
				int inA = a + half, inF = f + half;
				boolean lineA = inA % 3 == 2, lineF = inF % 3 == 2;
				if (!lineA && !lineF || isKept(a, f) || inA == 2 * half || inF == 2 * half) continue;
				int ca = inA / 3, cf = inF / 3;
				if (lineA != lineF && (lineA ? right[ca][cf] : ahead[ca][cf])) continue;
				for (int up = 1; up <= room.height(); up++) put(a, up, f, aged(x(a, f), up, z(a, f), lineA && lineF ? Stuff.TRIM : Stuff.STONE));
				if (lineA && lineF && luck(5) == 0) put(a, 2, f, Stuff.GLOW);
			}
		}
		// Those who did not come out again.
		int told = 0;
		for (int i = 0; i < 200 && told < Math.min(8, dungeon.victims().size()); i++) {
			int a = luck(2 * half + 1) - half, f = luck(2 * half + 1) - half;
			if (!d.isSolid(x(a, f), room.y() + 2, z(a, f)) || !room.isInside(a, f)) continue;
			Side[] sides = {Side.NORTH, Side.EAST, Side.SOUTH, Side.WEST};
			Side side = sides[luck(4)];
			if (!d.isFree(x(a, f) + side.dx(), room.y() + 2, z(a, f) + side.dz())) continue;
			put(a, 2, f, Stuff.CARVED);
			spot(Spot.Kind.TABLET, x(a, f), room.y() + 2, z(a, f), side, number, dungeon.victims().get(told++));
		}
		for (int i = 0; i < 2; i++) for (int tries = 0; tries < 60; tries++) {
			int a = luck(2 * half + 1) - half, f = luck(2 * half - 7) - half + 8;
			if (!isFree(a, f) || taken(a, f)) continue;
			spot(i == 0 ? Spot.Kind.CACHE : Spot.Kind.GUARD, a, 1, f, back(), number);
			break;
		}
	}
}
