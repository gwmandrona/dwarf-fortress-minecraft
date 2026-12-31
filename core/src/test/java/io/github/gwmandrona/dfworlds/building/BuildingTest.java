package io.github.gwmandrona.dfworlds.building;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import io.github.gwmandrona.dfworlds.trade.Stall;

class BuildingTest {
	private static final Side[] ROUND = {Side.NORTH, Side.EAST, Side.SOUTH, Side.WEST};
	private static final int[][] HOMES = {{9, 9, 1}, {9, 11, 2}, {11, 9, 2}, {11, 11, 3}, {11, 11, 1}, {9, 9, 3}};

	private record Size(int width, int depth, int storeys) {}

	@FunctionalInterface
	private interface Check { void run(Look look, Size size, Drawing drawing); }

	/** Every kind of building in every size that towns have, in a few tastes. */
	private static void each(Check check) {
		for (Culture culture : Culture.values()) {
			for (Region region : new Region[] {Region.OAK, Region.SAND}) {
				for (Kind kind : Kind.values()) {
					if (!kind.hasWalls()) continue;
					for (int taste = 0; taste < (kind.isHome() ? 6 : 8); taste++) {
						Look look = new Look(culture, region, kind, taste % 3, taste * 7919 + kind.ordinal());
						for (Size size : sizes(kind, taste)) check.run(look, size, Architect.draw(look, size.width, size.depth, size.storeys));
					}
				}
			}
		}
	}

	private static List<Size> sizes(Kind kind, int taste) {
		return switch (kind) {
			case SHRINE -> List.of(new Size(9, 9, 1));
			case TOMB -> List.of(new Size(13, 13, 1));
			case GATE -> List.of(new Size(13, 13, 3));
			case TOWER -> List.of(new Size(13, 13, 6));
			case TAVERN, LIBRARY, MARKET -> List.of(new Size(13, 13, 2), new Size(29, 13, 2));
			case MEAD_HALL -> List.of(new Size(13, 13, 2), new Size(13, 27, 2));
			case ALCHEMISTS_HALL, SMITHS_HALL, HUNTERS_LODGE -> List.of(new Size(13, 13, 2), new Size(29, 13, 2));
			case THIEVES_DEN -> List.of(new Size(13, 13, 2));
			case GUILDHALL -> List.of(new Size(13, 13, 2));
			case TRADING_HALL -> List.of(new Size(29, 29, 2));
			case KEEP -> List.of(new Size(13, 13, 2), new Size(13, 13, 3), new Size(29, 29, 3));
			case TEMPLE -> List.of(new Size(13, 13, 2), new Size(13, 13, 3), new Size(25, 29, 3));
			default -> List.of(new Size(HOMES[taste][0], HOMES[taste][1], HOMES[taste][2]));
		};
	}

	/** Air, and what a person walks through. */
	static boolean isOpen(Drawing d, int x, int y, int z) {
		Brick brick = d.get(x, y, z);
		if (brick == null || brick.isAir() || brick.shape() == Shape.DOOR || brick.shape() == Shape.BUTTON) return true;
		return switch (brick.stuff()) {
			case LADDER, BANNER, COBWEB, GRASS, FLOWER, CROP, TORCH, VINE -> true;
			case LANTERN, SOUL_LANTERN, CHAIN -> false;
			default -> d.get(x, y - 1, z) != null && d.get(x, y - 1, z).shape() == Shape.DOOR;
		};
	}

	private static boolean isStair(Drawing d, int x, int y, int z) { return d.get(x, y, z) != null && d.get(x, y, z).shape() == Shape.STAIR; }

	/** Every place that can be reached on foot, without jumping onto furniture. */
	static Set<List<Integer>> walk(Drawing d, int x, int y, int z, int reachX, int reachZ) {
		Set<List<Integer>> seen = new HashSet<>();
		ArrayDeque<List<Integer>> next = new ArrayDeque<>(List.of(List.of(x, y, z)));
		while (!next.isEmpty()) {
			List<Integer> at = next.poll();
			if (!seen.add(at)) continue;
			int ax = at.get(0), ay = at.get(1), az = at.get(2);
			if (d.stuff(ax, ay, az) == Stuff.LADDER && isOpen(d, ax, ay + 2, az)) next.add(List.of(ax, ay + 1, az));
			if (d.stuff(ax, ay - 1, az) == Stuff.LADDER) next.add(List.of(ax, ay - 1, az));
			for (Side side : ROUND) {
				int nx = ax + side.dx(), nz = az + side.dz();
				if (Math.abs(nx) > reachX || Math.abs(nz) > reachZ) continue;
				for (int up = -1; up <= 1; up++) {
					int ny = ay + up;
					if (!isOpen(d, nx, ny, nz) || !isOpen(d, nx, ny + 1, nz) || isOpen(d, nx, ny - 1, nz) && d.stuff(nx, ny, nz) != Stuff.LADDER) continue;
					boolean stair = isStair(d, nx, ny - 1, nz) || isStair(d, ax, ay - 1, az);
					if (up == 1 && !stair && !isOpen(d, ax, ay + 2, az) || up == -1 && !isOpen(d, nx, ay + 1, nz)) continue;
					next.add(List.of(nx, ny, nz));
				}
			}
		}
		return seen;
	}

	@Test
	void everyFloorCanBeReachedFromTheDoor() {
		List<String> wrong = new ArrayList<>();
		each((look, size, d) -> {
			String name = look + " " + size;
			int hx = size.width / 2, hz = size.depth / 2;
			if (d.get(0, 1, hz) == null || d.get(0, 1, hz).shape() != Shape.DOOR) wrong.add("No door: " + name);
			if (d.stuff(hx, 2, 0) != Stuff.CARVED) wrong.add("No engraving: " + name);
			Set<List<Integer>> seen = walk(d, 0, 1, hz + 1, hx, hz);
			seen.addAll(walk(d, 0, 1, hz, hx, hz));
			for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
				if (look.kind() == Kind.GATE) continue;
				if (!seen.contains(List.of(x, 1, z))) wrong.add("Something stands in the middle at " + x + ", " + z + " of " + name);
			}
			if (!d.isSolid(0, 0, 0)) wrong.add("No floor: " + name);
			if (look.kind() == Kind.GATE) return;
			if (java.util.stream.IntStream.rangeClosed(3, 40).allMatch(y -> d.isFree(0, y, 0))) wrong.add("No roof: " + name);
			boolean high = look.kind() == Kind.TEMPLE || look.kind() == Kind.MEAD_HALL;
			for (int storey = 1; storey < size.storeys && !high; storey++) {
				int y = storey * Frame.STOREY + 1;
				boolean cellar = look.culture() == Culture.DWARF && look.kind().isHome();
				if (seen.stream().noneMatch(at -> at.get(1) == (cellar ? 1 - Frame.STOREY : y))) wrong.add("No way to floor " + storey + " of " + name);
			}
			List<int[]> room = Architect.room(d);
			if (room.size() < 9) wrong.add("Only room for " + room.size() + " in " + name);
			for (int[] at : room) if (Math.abs(at[0]) >= hx || Math.abs(at[1]) >= hz || !seen.contains(List.of(at[0], 1, at[1]))) wrong.add("Not in the room: " + at[0] + ", " + at[1] + " of " + name);
			if (look.kind() == Kind.TRADING_HALL) checkTrade(d, seen, name, wrong);
			if (look.kind() == Kind.THIEVES_DEN && seen.stream().filter(at -> at.get(1) == GuildHouse.CELLAR + 1).count() < 40) wrong.add("No way to the cellar of " + name);
			if (look.kind() == Kind.TOMB && seen.stream().noneMatch(at -> at.get(1) == -5)) wrong.add("No way to the crypt of " + name);
			// Whatever holds something can be used.
			for (Stuff stuff : new Stuff[] {Stuff.ALTAR, Stuff.LECTERN, Stuff.BARREL, Stuff.BOOKCASE}) {
				List<int[]> places = Architect.find(d, stuff);
				boolean needed = switch (stuff) {
					case ALTAR -> look.kind() == Kind.TEMPLE || look.kind() == Kind.SHRINE;
					case LECTERN -> look.kind() == Kind.KEEP || look.kind() == Kind.GUILDHALL || look.kind() == Kind.MEAD_HALL || look.kind() == Kind.TOWER;
					case BARREL -> look.kind() == Kind.TAVERN || look.kind() == Kind.MARKET || look.kind().ordinal() >= Kind.ALCHEMISTS_HALL.ordinal() && look.kind().ordinal() <= Kind.THIEVES_DEN.ordinal();
					default -> look.kind() == Kind.LIBRARY;
				};
				if (needed && places.isEmpty()) wrong.add("No " + stuff + ": " + name);
				boolean fixed = stuff == Stuff.ALTAR || stuff == Stuff.LECTERN;
				if (needed && fixed && !(places.getFirst()[0] == 0 && places.getFirst()[1] == 1 && places.getFirst()[2] == -hz + 2)) wrong.add(stuff + " not at its place: " + name);
				for (int[] at : needed ? places : List.<int[]>of()) {
					boolean reached = seen.stream().anyMatch(s -> Math.abs(s.get(0) - at[0]) <= 2 && Math.abs(s.get(2) - at[2]) <= 2 && Math.abs(s.get(1) - at[1]) <= 1);
					if (!reached) wrong.add("Nobody can use the " + stuff + " at " + List.of(at[0], at[1], at[2]) + " of " + name);
				}
			}
			d.each((x, y, z, brick) -> {
				boolean door = brick.shape() == Shape.DOOR && !seen.contains(List.of(x, y, z));
				boolean bed = brick.stuff() == Stuff.BED && seen.stream().noneMatch(s -> s.get(1) == y && Math.abs(s.get(0) - x) <= 1 && Math.abs(s.get(2) - z) <= 1);
				if (door || bed) wrong.add("Nobody gets to the " + (door ? "door" : "bed") + " at " + List.of(x, y, z) + " of " + name);
			});
			if (look.kind().isHome() && Architect.workplace(d, look.kind()).isEmpty()) wrong.add("Nothing to work at: " + name);
			if (look.kind().isHome() && Architect.find(d, Stuff.BED).isEmpty()) wrong.add("No bed: " + name);
		});
		assertTrue(wrong.isEmpty(), wrong.size() + " wrong, such as\n" + String.join("\n", wrong));
	}

	/** Every trader has a place that people can get to, and speaks to customers across a counter. */
	private static void checkTrade(Drawing d, Set<List<Integer>> seen, String name, List<String> wrong) {
		for (Stall stall : Stall.values()) {
			int[] at = TradeFloor.trader(stall);
			if (!seen.contains(List.of(at[0], 1, at[1]))) wrong.add("Nobody gets to the stall for " + stall + " of " + name);
			if (!seen.contains(List.of(at[0] < 0 ? -5 : 5, 1, at[1]))) wrong.add("No room in front of " + stall + " of " + name);
		}
		int[] banker = TradeFloor.banker();
		if (!seen.contains(List.of(banker[0], 1, banker[1])) || !seen.contains(List.of(0, 1, banker[1] + 2))) wrong.add("No room at the bank of " + name);
		List<int[]> notices = TradeFloor.notices(d);
		if (notices.size() != 12) wrong.add(notices.size() + " notices in " + name);
		for (int[] at : notices) if (!d.isSolid(at[0], at[1], at[2] - 1) || !seen.contains(List.of(at[0], 1, at[2] + 1))) wrong.add("A notice hangs badly in " + name);
	}

	@Test
	void theSameHouseIsAlwaysDrawnTheSame() {
		each((look, size, d) -> {
			Drawing again = Architect.draw(look, size.width, size.depth, size.storeys);
			assertEquals(d.size(), again.size());
			d.each((x, y, z, brick) -> assertEquals(brick, again.get(x, y, z)));
		});
	}

	@Test
	void ruinsCanBeEntered() {
		each((look, size, d) -> {
			for (Decay decay : Decay.values()) {
				Drawing worn = Architect.draw(look, size.width, size.depth, size.storeys, decay);
				int hz = size.depth / 2;
				Set<List<Integer>> seen = walk(worn, 0, 1, hz, size.width / 2, hz);
				if (look.kind() != Kind.GATE) assertTrue(seen.contains(List.of(0, 1, 0)), () -> decay + ": no way into " + look + size);
				assertEquals(Stuff.CARVED, worn.stuff(size.width / 2, 2, 0));
				if (decay != Decay.WHOLE && decay != Decay.ROBBED) assertTrue(Architect.find(worn, Stuff.BED).isEmpty());
			}
		});
	}

	/** The game drops lamps, candles and ladders that nothing holds as soon as something changes beside them. */
	@Test
	void nothingFallsOff() {
		Set<String> wrong = new java.util.TreeSet<>();
		each((look, size, whole) -> {
			for (Decay decay : new Decay[] {Decay.WHOLE, Decay.ROBBED, Decay.EMPTY}) loose(look, Architect.draw(look, size.width, size.depth, size.storeys, decay), decay + " " + look.culture() + " " + (look.kind().isHome() ? "home" : look.kind()) + " " + size, wrong);
		});
		for (Region region : Region.values()) for (Culture culture : Culture.values()) {
			for (Yard yard : Yard.values()) loose(null, yard.draw(new Look(culture, region, Kind.HOME, 1, 3), true), "yard " + yard, wrong);
			for (int taste = 0; taste < 4; taste++) for (Kind kind : new Kind[] {Kind.LOST_HALL, Kind.BARROW, Kind.MAZE}) {
				Drawing drawing = Architect.draw(new Look(culture, region, kind, 1, taste), kind == Kind.MAZE ? 25 : kind == Kind.BARROW ? 21 : 17, 17, 1);
				loose(null, drawing, kind + " " + culture, wrong);
			}
			for (int taste = 0; taste < 4; taste++) for (Kind kind : new Kind[] {Kind.LAIR, Kind.TENT, Kind.FIRE}) loose(null, Architect.draw(new Look(culture, region, kind, 1, taste), 5, 5, 1), kind + " " + culture, wrong);
		}
		for (boolean ruined : new boolean[] {false, true}) loose(null, Depths.greatHall(new Look(Culture.DWARF, Region.SPRUCE, Kind.HOME, 2, 1), ruined), "great hall", wrong);
		assertTrue(wrong.isEmpty(), wrong.size() + " wrong, such as\n" + String.join("\n", wrong));
	}

	private static void loose(Look look, Drawing d, String name, Set<String> wrong) {
		d.each((x, y, z, brick) -> {
			boolean held = switch (brick.stuff()) {
				case LANTERN, SOUL_LANTERN -> brick.side() == Side.UP ? holdsBelow(d.get(x, y + 1, z)) : holdsAbove(d.get(x, y - 1, z)) || y == 0 && d.get(x, y - 1, z) == null || y == 1 && d.get(x, 0, z) == null;
				case CANDLE -> holdsAbove(d.get(x, y - 1, z)) || y == 1 && d.get(x, 0, z) == null;
				case TORCH -> brick.side() == Side.UP ? holdsAbove(d.get(x, y - 1, z)) || y == 1 && d.get(x, 0, z) == null : isWall(d.get(x - brick.side().dx(), y, z - brick.side().dz()));
				case LADDER -> isWall(d.get(x - brick.side().dx(), y, z - brick.side().dz()));
				case BANNER -> brick.side() == Side.UP || d.get(x - brick.side().dx(), y, z - brick.side().dz()) != null && !d.isFree(x - brick.side().dx(), y, z - brick.side().dz());
				default -> brick.shape() != Shape.CARPET && brick.shape() != Shape.DOOR || y == 0 || d.get(x, y - 1, z) == null && y == 1 || !d.isFree(x, y - 1, z);
			};
			if (!held) wrong.add(brick.stuff() + " " + brick.shape() + " " + brick.side() + " held by " + (brick.side() == Side.UP && brick.stuff().name().contains("LANTERN") ? d.get(x, y + 1, z) : d.get(x, y - 1, z)) + " in " + name.replaceAll("Size.*", ""));
		});
	}

	private static boolean isWall(Brick brick) { return brick != null && brick.isSolid() && brick.shape() == Shape.FULL; }

	private static boolean holdsBelow(Brick brick) {
		return brick != null && !brick.isAir() && (brick.stuff() == Stuff.CHAIN || brick.shape() == Shape.FENCE || brick.shape() == Shape.WALL || brick.stuff().solid && (brick.shape() == Shape.FULL || brick.shape() == Shape.SLAB || brick.shape() == Shape.STAIR) || brick.stuff() == Stuff.GLOW);
	}

	private static boolean holdsAbove(Brick brick) {
		return brick != null && !brick.isAir() && (brick.shape() == Shape.FENCE || brick.shape() == Shape.WALL || brick.shape() == Shape.LID || brick.stuff().solid && (brick.shape() == Shape.FULL || brick.shape() == Shape.SHELF || brick.shape() == Shape.ARCH));
	}

	@Test
	void housesStayNearTheirPlots() {
		each((look, size, d) -> d.each((x, y, z, brick) -> {
			if (brick.isAir()) return;
			int out = Math.max(Math.abs(x) - size.width / 2, Math.abs(z) - size.depth / 2);
			assertTrue(out <= 3, () -> brick + " is too far out of " + look + size);
			// Streets are two blocks from the largest plots.
			assertTrue(out <= 1 || y >= 4, () -> brick + " at " + x + ", " + y + ", " + z + " is in the way beside " + look + size);
		}));
	}

	@Test
	void roomsInTheRockAreOpenAndClosedToTheRock() {
		for (Kind kind : Kind.values()) {
			if (!kind.hasWalls() || kind == Kind.GATE) continue;
			for (Decay decay : Decay.values()) {
				for (int taste = 0; taste < 5; taste++) {
					Look look = new Look(Culture.DWARF, Region.SPRUCE, kind, 1, taste);
					int size = kind.isHome() ? 9 + taste % 2 * 2 : kind == Kind.SHRINE ? 9 : kind == Kind.TRADING_HALL ? 29 : 13, half = size / 2;
					Drawing d = Depths.room(look, size, size, decay);
					Set<List<Integer>> seen = walk(d, 0, 1, half, half, half);
					if (kind == Kind.TRADING_HALL && decay == Decay.WHOLE) {
						List<String> wrong = new ArrayList<>();
						checkTrade(d, seen, "the rock", wrong);
						Set<String> loose = new java.util.TreeSet<>();
						loose(null, d, "the rock", loose);
						assertTrue(wrong.isEmpty() && loose.isEmpty(), wrong + ", " + loose);
					}
					for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) assertTrue(seen.contains(List.of(x, 1, z)), () -> decay + " " + look);
					for (int x = -half; x <= half; x++) for (int z = -half; z <= half; z++) for (int y = 1; y < 5; y++) {
						boolean door = x == 0 && z == half && y <= 2;
						if (Math.max(Math.abs(x), Math.abs(z)) == half && !door) assertFalse(d.isFree(x, y, z), kind + " is open to the rock");
					}
				}
			}
		}
	}

	@Test
	void wallsAreClosedExceptAtTheirGates() {
		Look look = new Look(Culture.HUMAN, Region.OAK, Kind.HOME, 2, 5);
		int reach = 45;
		for (int slope = 0; slope <= 2; slope++) {
			int steep = slope;
			io.github.gwmandrona.dfworlds.geo.SurfaceHeight ground = (x, z) -> 70 + Math.floorDiv(x * steep, 5);
			Drawing d = new Drawing();
			for (int side = 0; side < 4; side++) Rampart.build(look, side, -reach, reach, reach, 8, 2, false, ground, ground, (x, y, z, brick) -> d.set(x, y - 70, z, brick));
			for (int along = -reach; along <= reach; along++) {
				boolean gate = Math.abs(Math.abs(along) - 8) <= 2;
				for (int[] at : new int[][] {{along, -reach}, {along, reach}, {-reach, along}, {reach, along}}) {
					int foot = ground.at(at[0], at[1]) - 70;
					for (int up = 1; up <= 3; up++) assertEquals(gate, d.isFree(at[0], foot + up, at[1]), "At " + at[0] + ", " + at[1] + ", slope " + steep);
				}
			}
		}
	}

	@Test
	void theMiddleOfOldPlacesCanBeReached() {
		for (Kind kind : new Kind[] {Kind.LOST_HALL, Kind.BARROW, Kind.MAZE, Kind.LAIR}) {
			for (int taste = 0; taste < 60; taste++) {
				int half = kind == Kind.MAZE ? 12 : kind == Kind.LAIR ? 5 : kind == Kind.BARROW ? 10 : 8 + taste % 3 * 3;
				Drawing drawing = Architect.draw(new Look(Culture.HUMAN, Region.OAK, kind, 1, taste), 2 * half + 1, 2 * half + 1, 1);
				String name = kind + " " + taste;
				for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) for (int y = 1; y <= 3; y++) assertTrue(drawing.isFree(x, y, z), name + ": something in the middle");
				Set<List<Integer>> seen = new HashSet<>(Set.of(List.of(0, half)));
				java.util.ArrayDeque<List<Integer>> open = new java.util.ArrayDeque<>(seen);
				assertTrue(drawing.isFree(0, 1, half), name + ": the way in is shut");
				while (!open.isEmpty()) {
					List<Integer> at = open.pop();
					for (int[] step : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
						int x = at.get(0) + step[0], z = at.get(1) + step[1];
						if (Math.max(Math.abs(x), Math.abs(z)) <= half && drawing.isFree(x, 1, z) && drawing.isFree(x, 2, z) && seen.add(List.of(x, z))) open.push(List.of(x, z));
					}
				}
				assertTrue(seen.contains(List.of(0, 0)), name + ": nobody can get to the middle");
			}
		}
	}
}
