package io.github.gwmandrona.dfworlds.fortress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SurveyTest {
	/** A floor plan of rooms three blocks high. The top row is z = 0. Furniture stands on the floor, at y = 1. */
	private static List<Room> survey(boolean roof, String... plan) {
		Survey.Ground ground = (x, y, z) -> {
			if (y <= 0) return Cell.WALL;
			boolean outside = z < 0 || z >= plan.length || x < 0 || x >= plan[z].length();
			char c = outside ? ' ' : plan[z].charAt(x);
			if (y > 3) return y == 4 && roof && !outside ? Cell.WALL : Cell.OPEN;
			if (c == '#') return Cell.WALL;
			if (c == 'D') return y < 3 ? Cell.DOOR : Cell.WALL;
			// This one is built into the wall.
			if (c == 'F' && y > 1) return Cell.WALL;
			return y > 1 ? Cell.OPEN : switch (c) {
				case 'b' -> Cell.BED;
				case 's' -> Cell.SEAT;
				case 'c' -> Cell.CHEST;
				case 'k' -> Cell.STOVE;
				case 'f', 'F' -> Cell.FORGE;
				case 'g' -> Cell.WHETSTONE;
				default -> Cell.OPEN;
			};
		};
		List<Spot> furniture = new ArrayList<>();
		for (int z = 0; z < plan.length; z++) {
			for (int x = 0; x < plan[z].length(); x++) {
				if (ground.at(x, 1, z).isFurniture()) furniture.add(new Spot(x, 1, z));
			}
		}
		return Survey.of(furniture, ground);
	}

	@Test
	void doorsDivideRooms() {
		List<Room> rooms = survey(true,
			"###########",
			"#b  D   k #",
			"#   #  c  #",
			"##D########",
			"#b  #ff   #",
			"#  bD     #",
			"###########");
		assertEquals(4, rooms.size());
		assertEquals(Set.of(RoomUse.BEDROOM), rooms.get(0).uses());
		assertEquals(Set.of(RoomUse.KITCHEN, RoomUse.STORE), rooms.get(1).uses());
		assertEquals(Set.of(RoomUse.DORMITORY), rooms.get(2).uses());
		assertEquals(Set.of(RoomUse.SMITHY), rooms.get(3).uses());
		assertEquals(6, rooms.getFirst().floor());
		Room.Furnishing stove = rooms.get(1).all(Cell.STOVE).getFirst();
		assertEquals(1, stove.beside().y(), "The cook would have to stand in the air");
	}

	@Test
	void aRoomNeedsARoofAndWalls() {
		assertTrue(survey(false, "#####", "#b  #", "#####").isEmpty(), "No roof");
		assertTrue(survey(true, "#####", "#b   ", "#####").isEmpty(), "No door");
		assertTrue(survey(true, "     ", " b c ", "     ").isEmpty(), "No walls");
	}

	@Test
	void workAndBedsDoNotGoTogether() {
		assertEquals(Set.of(RoomUse.DORMITORY, RoomUse.BARRACKS), survey(true, "#####", "#b g#", "#c  #", "#####").getFirst().uses());
	}

	@Test
	void aHallNeedsSeatsAndSpace() {
		String[] hall = {"########", "#s    s#", "#      #", "#      #", "#s    s#", "########"};
		assertEquals(Set.of(RoomUse.HALL), survey(true, hall).getFirst().uses());
		hall[1] = "#s     #";
		assertEquals(Set.of(), survey(true, hall).getFirst().uses());
	}

	@Test
	void furnitureInTheWallBelongsToOneRoomOnly() {
		List<Room> rooms = survey(true, "#######", "#  F c#", "#c #  #", "#######");
		assertEquals(2, rooms.size());
		assertEquals(1, rooms.stream().mapToInt(r -> r.count(Cell.FORGE)).sum());
	}
}
