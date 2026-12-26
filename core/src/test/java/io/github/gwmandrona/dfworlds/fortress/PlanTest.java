package io.github.gwmandrona.dfworlds.fortress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PlanTest {
	private static Plan plan(PlanKind kind, Spot a, Side faceA, Spot b, Side faceB, int size) {
		return Plan.of(kind, new Plan.Click(a, faceA), new Plan.Click(b, faceB), size, Side.SOUTH, "stone_bricks");
	}

	private static long count(Plan plan, Piece.Part part) {
		return plan.pieces().stream().filter(p -> p.part() == part).count();
	}

	private static Piece at(Plan plan, int x, int y, int z) {
		return plan.pieces().stream().filter(p -> p.at().equals(new Spot(x, y, z))).findFirst().orElse(null);
	}

	@Test
	void aPitGoesDownLayerByLayer() {
		Plan pit = plan(PlanKind.DIG, new Spot(4, 10, 4), Side.UP, new Spot(0, 10, 2), Side.UP, 3);
		assertEquals(new Spot(0, 8, 2), pit.low());
		assertEquals(new Spot(4, 10, 4), pit.high());
		assertEquals(45, pit.pieces().size());
		assertTrue(pit.pieces().stream().allMatch(p -> p.part() == Piece.Part.EMPTY && p.stage() == 10 - p.at().y()));
		assertEquals(Job.MINER, pit.job());
	}

	@Test
	void aTunnelGoesIntoTheSlopeSliceBySlice() {
		// The west side of a hill, so inwards is east.
		Plan tunnel = plan(PlanKind.DIG, new Spot(5, 10, 0), Side.WEST, new Spot(5, 12, 2), Side.WEST, 6);
		assertEquals(new Spot(5, 10, 0), tunnel.low());
		assertEquals(new Spot(10, 12, 2), tunnel.high());
		assertTrue(tunnel.pieces().stream().allMatch(p -> p.stage() == p.at().x() - 5));
	}

	@Test
	void stairsGoDownFromTheFirstCorner() {
		Plan stairs = plan(PlanKind.STAIRS, new Spot(0, 10, 9), Side.UP, new Spot(1, 11, 2), Side.UP, 1);
		assertEquals(16, count(stairs, Piece.Part.STEP));
		assertEquals(Piece.Part.STEP, at(stairs, 0, 10, 9).part());
		Piece last = at(stairs, 1, 3, 2);
		assertEquals(Piece.Part.STEP, last.part());
		assertEquals(7, last.stage());
		assertEquals(Side.NORTH, stairs.way());
		assertEquals(Piece.Part.EMPTY, at(stairs, 1, 6, 2).part());
		// The ground above stays, once there is room to stand.
		assertEquals(null, at(stairs, 1, 7, 2));
		assertEquals(null, at(stairs, 0, 9, 9));
	}

	@Test
	void aHouseIsClosedAndHasADoorAndLight() {
		Plan house = plan(PlanKind.HOUSE, new Spot(0, 9, 0), Side.UP, new Spot(6, 9, 4), Side.UP, 3);
		assertEquals(new Spot(0, 10, 0), house.low());
		assertEquals(new Spot(6, 15, 4), house.high());
		assertEquals(new Spot(3, 10, 4), house.door());
		assertEquals(1, count(house, Piece.Part.DOOR));
		assertEquals(1, count(house, Piece.Part.TORCH));
		assertEquals(4 * 3, count(house, Piece.Part.POST));
		assertTrue(count(house, Piece.Part.WINDOW) >= 4);
		// Two slopes on either side that stick out all round, and the ridge.
		assertEquals(6 * 9, count(house, Piece.Part.SLOPE));
		assertEquals(9, count(house, Piece.Part.RIDGE));
		assertEquals(Side.SOUTH, house.upwards(new Spot(3, 13, 0)));
		assertEquals(Side.NORTH, house.wallBehind(new Spot(3, 11, 1)));
		// The upper half comes with the lower.
		assertEquals(null, at(house, 3, 11, 4));
		// What the settlers build is a room to them.
		Set<Spot> solid = new HashSet<>();
		house.pieces().stream().filter(p -> p.part().isLaid()).forEach(p -> solid.add(p.at()));
		Spot chest = new Spot(1, 10, 1);
		List<Room> rooms = Survey.of(List.of(chest), (x, y, z) -> {
			Spot spot = new Spot(x, y, z);
			return spot.equals(chest) ? Cell.CHEST : y < 10 || solid.contains(spot) ? Cell.WALL : x == 3 && z == 4 && y < 12 ? Cell.DOOR : Cell.OPEN;
		});
		assertEquals(1, rooms.size());
		assertEquals(Set.of(RoomUse.STORE), rooms.getFirst().uses());
	}

	@Test
	void aHouseIsBuiltFromTheGroundUp() {
		Plan house = plan(PlanKind.HOUSE, new Spot(0, 9, 0), Side.UP, new Spot(5, 9, 5), Side.UP, 2);
		List<Piece.Part> order = house.pieces().stream().sorted(Comparator.comparingInt(Piece::stage)).map(Piece::part).distinct().toList();
		assertEquals(Piece.Part.EMPTY, order.getFirst());
		assertEquals(List.of(Piece.Part.DOOR, Piece.Part.TORCH), order.subList(order.size() - 2, order.size()));
		int wall = at(house, 0, 10, 0).stage(), higher = at(house, 0, 11, 0).stage(), roof = at(house, 2, 14, 2).stage();
		assertTrue(wall < higher && higher < roof);
	}

	@Test
	void everyHouseIsClosed() {
		for (Side door : new Side[] {Side.NORTH, Side.SOUTH, Side.WEST, Side.EAST}) {
			for (int width = 4; width <= 16; width++) {
				for (int depth = 4; depth <= 16; depth += 3) {
					Plan house = Plan.of(PlanKind.HOUSE, new Plan.Click(new Spot(0, 9, 0), Side.UP), new Plan.Click(new Spot(width - 1, 9, depth - 1), Side.UP), 2 + width % 3, door, "oak_planks");
					Set<Spot> closed = new HashSet<>();
					house.pieces().stream().filter(p -> p.part().isLaid()).forEach(p -> closed.add(p.at()));
					closed.add(house.door());
					closed.add(house.door().towards(Side.UP));
					Deque<Spot> open = new ArrayDeque<>(List.of(new Spot(width / 2, 10, depth / 2)));
					Set<Spot> room = new HashSet<>(open);
					while (!open.isEmpty()) {
						Spot spot = open.pop();
						assertTrue(spot.y() <= house.high().y(), width + " x " + depth + ", door " + door + ": a hole in the roof");
						for (Side side : Side.values()) {
							Spot next = spot.towards(side);
							if (next.y() >= 10 && !closed.contains(next) && room.add(next)) open.push(next);
						}
					}
					assertTrue(room.stream().allMatch(s -> s.x() > 0 && s.x() < house.high().x() && s.z() > 0 && s.z() < house.high().z()), width + " x " + depth + ", door " + door + ": a hole");
				}
			}
		}
	}

	@Test
	void ordersFromBeforeKeepTheirFlatRoof() {
		Plan old = new Plan(PlanKind.HOUSE, new Spot(0, 10, 0), new Spot(6, 13, 4), Side.SOUTH, "stone_bricks");
		assertEquals(20 * 3 - 2 + 35, count(old, Piece.Part.BLOCK));
		assertEquals(0, count(old, Piece.Part.SLOPE));
	}

	@Test
	void longHousesGetMoreLight() {
		for (Side door : new Side[] {Side.NORTH, Side.SOUTH, Side.WEST, Side.EAST}) {
			Plan house = Plan.of(PlanKind.HOUSE, new Plan.Click(new Spot(0, 9, 0), Side.UP), new Plan.Click(new Spot(11, 9, 11), Side.UP), 3, door, "oak_planks");
			List<Piece> torches = house.pieces().stream().filter(p -> p.part() == Piece.Part.TORCH).toList();
			assertEquals(3, torches.size());
			Set<Spot> walls = new HashSet<>();
			house.pieces().stream().filter(p -> p.part() == Piece.Part.BLOCK).forEach(p -> walls.add(p.at()));
			for (Piece torch : torches) assertTrue(walls.contains(torch.at().towards(house.wallBehind(torch.at()))), door + ": nothing behind " + torch.at());
			assertEquals(Job.CARPENTER, house.job());
		}
	}

	@Test
	void wallsFloorsAndFillings() {
		Plan walls = plan(PlanKind.WALLS, new Spot(0, 9, 0), Side.UP, new Spot(4, 10, 4), Side.UP, 3);
		assertEquals(10, walls.low().y());
		assertEquals(16 * 3, walls.pieces().size());
		assertEquals(5 * 2, plan(PlanKind.WALLS, new Spot(0, 9, 0), Side.UP, new Spot(4, 9, 0), Side.UP, 2).pieces().size());
		Plan floor = plan(PlanKind.FLOOR, new Spot(0, 9, 0), Side.UP, new Spot(4, 9, 4), Side.UP, 7);
		assertEquals(9, floor.low().y());
		assertEquals(25, count(floor, Piece.Part.GROUND));
		assertEquals(50, plan(PlanKind.FILL, new Spot(0, 9, 0), Side.UP, new Spot(4, 9, 4), Side.UP, 2).pieces().size());
		assertEquals(Job.MASON, walls.job());
	}

	@Test
	void nobodyTakesOnTooMuch() {
		assertTrue(plan(PlanKind.DIG, new Spot(0, 9, 0), Side.UP, new Spot(32, 9, 0), Side.UP, 1).problem().isPresent());
		assertTrue(plan(PlanKind.DIG, new Spot(0, 9, 0), Side.UP, new Spot(31, 9, 31), Side.UP, 5).problem().isPresent());
		assertTrue(plan(PlanKind.DIG, new Spot(0, 9, 0), Side.UP, new Spot(31, 9, 31), Side.UP, 4).problem().isEmpty());
		assertTrue(plan(PlanKind.HOUSE, new Spot(0, 9, 0), Side.UP, new Spot(2, 9, 8), Side.UP, 3).problem().isPresent());
		assertTrue(plan(PlanKind.STAIRS, new Spot(0, 9, 0), Side.UP, new Spot(0, 9, 0), Side.UP, 1).problem().isPresent());
		assertTrue(plan(PlanKind.FELL, new Spot(0, 9, 0), Side.UP, new Spot(31, 9, 31), Side.UP, 1).problem().isEmpty());
	}

	@Test
	void sidesAreWhereMinecraftHasThem() {
		assertEquals(Side.UP, Side.DOWN.opposite());
		assertEquals(Side.SOUTH, Side.NORTH.opposite());
		assertEquals(Side.EAST, Side.WEST.opposite());
		assertEquals(Side.EAST, Side.towards(3, -2));
		assertEquals(Side.NORTH, Side.towards(1, -2));
	}
}
