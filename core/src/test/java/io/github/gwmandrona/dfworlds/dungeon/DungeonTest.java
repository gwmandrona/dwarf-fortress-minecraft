package io.github.gwmandrona.dfworlds.dungeon;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.building.*;
import io.github.gwmandrona.dfworlds.dungeon.Room.Role;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.fortress.Side;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.*;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Digs the dungeons of a real world and of the sample, and walks through every one of them. */
class DungeonTest {
	private static final int TOMB = 85;
	private static final Look LOOK = new Look(Culture.HUMAN, io.github.gwmandrona.dfworlds.building.Region.OAK, Kind.BARROW, 1, 5);
	private static History realms;
	private static Lore lore;
	private static Map<Integer, Dungeon> all;

	private record Cell(int x, int y, int z) {}

	@BeforeAll
	static void load(@TempDir Path empty) {
		ExportLibrary library = new ExportLibrary(empty);
		realms = new History(library.load("built-in/realms_of_soul"));
		lore = new Lore(realms);
		all = dig(lore);
		all.putAll(dig(new Lore(new History(library.load(ExportLibrary.SAMPLE)))).entrySet().stream().collect(Collectors.toMap(e -> -1 - e.getKey(), Map.Entry::getValue)));
	}

	private static Map<Integer, Dungeon> dig(Lore lore) {
		Map<Integer, Dungeon> found = new TreeMap<>();
		for (Site site : lore.history().world().sites()) Dungeon.of(lore, site, (x, z) -> 0, 10, -100, (a, b, c, d) -> true).ifPresent(d -> found.put(site.id(), d));
		return found;
	}

	@Test
	void everyWildPlaceWithSomebodyInItHasOne() {
		Map<Make, Long> counts = all.entrySet().stream().filter(e -> e.getKey() >= 0).map(Map.Entry::getValue).collect(Collectors.groupingBy(Dungeon::make, TreeMap::new, Collectors.counting()));
		assertEquals(3, counts.get(Make.TOMB), counts.toString());
		assertEquals(3, counts.get(Make.VAULT));
		assertEquals(1, counts.get(Make.MAZE));
		assertEquals(25, counts.get(Make.LOST));
		assertTrue(counts.get(Make.DEN) > 40, counts.toString());
		Map<Integer, Long> dangers = all.values().stream().collect(Collectors.groupingBy(Dungeon::danger, TreeMap::new, Collectors.counting()));
		assertTrue(dangers.size() >= 4, "They are all alike: " + dangers);
	}

	@Test
	void thoseWhoAreReallyBuriedLieInTheTomb() {
		Dungeon tomb = all.get(TOMB);
		assertEquals(5, lore.buriedAt(TOMB).size());
		Set<Integer> lying = tomb.rooms().stream().map(Room::figure).filter(f -> f >= 0).collect(Collectors.toSet());
		assertEquals(lore.buriedAt(TOMB).stream().map(b -> b.figure().id()).collect(Collectors.toSet()), lying);
		assertEquals(tomb.lord(), tomb.master().figure());
		for (int i = 0; i < tomb.rooms().size(); i++) {
			int figure = tomb.rooms().get(i).figure();
			if (figure >= 0) assertTrue(tomb.graves().get(i).contains(realms.figureName(figure)), tomb.graves().get(i));
		}
	}

	@Test
	void everyRiddleCanBeSolvedWithWhatIsWrittenThere() {
		int riddles = 0;
		for (Dungeon dungeon : all.values()) {
			Riddle riddle = dungeon.riddle();
			if (riddle == null) continue;
			riddles++;
			assertEquals(riddle.answers().size(), new HashSet<>(riddle.answers()).size(), riddle.toString());
			String written = Delve.draw(dungeon, LOOK).spots().stream().filter(s -> s.kind() == Spot.Kind.TABLET).map(Spot::text).collect(Collectors.joining(" "));
			if (dungeon.make() == Make.MAZE) continue;
			for (int right : riddle.right()) assertTrue(written.contains(riddle.answers().get(right)), dungeon.site() + ": " + riddle + " in " + written);
		}
		assertTrue(riddles > 15, riddles + " riddles");
	}

	@Test
	void peopleTalkAboutATombUntilItIsSilent() {
		QuestMaker maker = new QuestMaker(realms, new Residents(realms), site -> all.containsKey(site));
		List<Quest> open = maker.open(List.of()).stream().filter(q -> q.kind() == Quest.Kind.CLEAR_DUNGEON).toList();
		assertEquals(6, open.stream().map(Quest::targetSiteId).distinct().count(), open.toString());
		Quest quest = open.stream().filter(q -> q.targetSiteId() == TOMB).findFirst().orElseThrow();
		Rumors.Rumor rumor = new Rumors(realms, maker, List.of()).about(TOMB).orElseThrow();
		assertEquals(Rumors.Kind.DUNGEON, rumor.kind());
		assertTrue(rumor.words().contains(Dungeon.word(all.get(TOMB).danger())), rumor.words());
		Deed deed = quest.deed(601, "Tester");
		assertEquals(Deed.Kind.CLEARED, deed.kind());
		assertTrue(maker.open(List.of(deed)).stream().noneMatch(q -> q.targetSiteId() == TOMB));
		assertTrue(new Rumors(realms, maker, List.of(deed)).about(TOMB).filter(r -> r.kind() == Rumors.Kind.DUNGEON).isEmpty());
	}

	@Test
	void noTwoHaveTheSamePlan() {
		Set<String> plans = all.values().stream().map(d -> d.rooms().stream().map(r -> r.x() + "/" + r.z()).collect(Collectors.joining(" "))).collect(Collectors.toSet());
		assertEquals(all.size(), plans.size());
	}

	@Test
	void theWayDownGetsBelowAValley() {
		Site site = realms.site(TOMB).orElseThrow();
		Dungeon deep = Dungeon.of(lore, site, (x, z) -> z < -30 ? -12 : 0, 10, -100, (a, b, c, d) -> true).orElseThrow();
		for (Room room : deep.rooms()) if (room.z() < -30) assertTrue(room.y() + room.height() + 1 < -12, room.toString());
		assertTrue(Dungeon.of(lore, site, (x, z) -> 0, 10, -100, (a, b, c, d) -> false).isEmpty());
		for (int depth = 8; depth <= 47; depth++) assertTrue(Shaft.to(depth).depth() >= depth);
	}

	@Test
	void everythingCanBeReachedOnFoot() {
		List<String> wrong = new ArrayList<>();
		for (Dungeon dungeon : all.values()) {
			Delve.Carving carving = Delve.draw(dungeon, LOOK);
			Set<Cell> doors = new HashSet<>();
			for (Spot spot : carving.spots()) {
				switch (spot.kind()) {
					case RIDDLE_BAR, MASTER_BAR, CRACK -> doors.add(new Cell(spot.x(), spot.y(), spot.z()));
					default -> { }
				}
			}
			Set<Cell> seen = walk(carving.drawing(), doors);
			String where = dungeon.make() + " " + dungeon.site();
			for (Room room : dungeon.rooms()) {
				boolean reached = false;
				for (int a = -2; a <= 2; a++) for (int f = -2; f <= 2; f++) reached |= seen.contains(new Cell(room.atX(a, f), room.y() + 1, room.atZ(a, f)));
				if (!reached) wrong.add(where + " never gets to its " + room.role());
			}
			int levers = 0;
			for (Spot spot : carving.spots()) {
				Cell at = new Cell(spot.x(), spot.y(), spot.z());
				boolean ok = switch (spot.kind()) {
					case GUARD, SLEEPER, MASTER, GIFTS, CACHE, SECRET_CACHE, HOARD -> {
						Brick on = carving.drawing().get(at.x, at.y, at.z), below = carving.drawing().get(at.x, at.y - 1, at.z);
						yield on != null && on.isAir() && below != null && !below.isAir() && isNear(seen, at);
					}
					case LEVER -> {
						levers++;
						Brick behind = carving.drawing().get(at.x - spot.side().dx(), at.y, at.z - spot.side().dz()), on = carving.drawing().get(at.x, at.y, at.z), above = carving.drawing().get(at.x, at.y + 1, at.z);
						yield behind != null && behind.isSolid() && on != null && on.isAir() && above != null && above.isAir() && isNear(seen, at);
					}
					case TABLET -> carving.drawing().get(at.x, at.y, at.z).stuff() == Stuff.CARVED && seen.stream().anyMatch(c -> Math.abs(c.x - at.x) <= 2 && Math.abs(c.z - at.z) <= 2 && Math.abs(c.y - at.y) <= 2);
					default -> true;
				};
				if (!ok) wrong.add(where + ": " + spot);
			}
			if (dungeon.riddle() != null && levers != dungeon.riddle().answers().size()) wrong.add(where + " has " + levers + " levers");
			for (Spot.Kind kind : List.of(Spot.Kind.MASTER, Spot.Kind.HOARD, Spot.Kind.WARNING)) if (carving.spots().stream().filter(s -> s.kind() == kind).count() != 1) wrong.add(where + " has no " + kind);
			carving.drawing().each((x, y, z, brick) -> {
				if (y <= -2 && brick.isAir() && !dungeon.contains(x, y, z, 0)) wrong.add(where + " does not know " + x + " " + y + " " + z);
				if (!brick.isAir()) return;
				// Nothing may be open to the rock around it.
				if (y < -1) for (Side side : Side.values()) if (carving.drawing().get(x + side.dx(), y + side.dy(), z + side.dz()) == null) wrong.add(where + " has a hole at " + x + " " + y + " " + z);
			});
		}
		assertTrue(wrong.isEmpty(), wrong.size() + " faults: " + String.join("\n", wrong.stream().distinct().limit(25).toList()));
	}

	private static boolean isNear(Set<Cell> seen, Cell at) {
		for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = -2; dy <= 1; dy++) if (seen.contains(new Cell(at.x + dx, at.y + dy, at.z + dz))) return true;
		return false;
	}

	/** Every cell where a player's feet can be, from the top of the stair on. */
	private static Set<Cell> walk(Drawing drawing, Set<Cell> doors) {
		Set<Cell> seen = new HashSet<>();
		Deque<Cell> next = new ArrayDeque<>();
		Cell start = new Cell(0, 0, 1);
		seen.add(start);
		next.add(start);
		while (!next.isEmpty()) {
			Cell from = next.poll();
			for (Side side : List.of(Side.NORTH, Side.EAST, Side.SOUTH, Side.WEST)) {
				for (int dy = -1; dy <= 1; dy++) {
					Cell to = new Cell(from.x + side.dx(), from.y + dy, from.z + side.dz());
					if (seen.contains(to) || !isOpen(drawing, doors, to) || !isOpen(drawing, doors, new Cell(to.x, to.y + 1, to.z)) || isOpen(drawing, doors, new Cell(to.x, to.y - 1, to.z))) continue;
					if (dy != 0 && !isOpen(drawing, doors, new Cell(dy < 0 ? to.x : from.x, Math.max(from.y, to.y) + 1, dy < 0 ? to.z : from.z))) continue;
					seen.add(to);
					next.add(to);
				}
			}
		}
		return seen;
	}

	private static boolean isOpen(Drawing drawing, Set<Cell> doors, Cell at) {
		Brick brick = drawing.get(at.x, at.y, at.z);
		if (brick == null) return at.y > 0 && Math.max(Math.abs(at.x), Math.abs(at.z)) < 6;
		return brick.isAir() || brick.shape() == Shape.CARPET || brick.stuff() == Stuff.COBWEB || brick.stuff() == Stuff.LADDER || doors.contains(at);
	}
}
