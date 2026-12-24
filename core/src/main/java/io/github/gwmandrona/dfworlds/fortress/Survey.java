package io.github.gwmandrona.dfworlds.fortress;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds the rooms in whatever a player has built. A room is any space that walls, a floor, a roof and doors close off,
 * with furniture in it.
 */
public final class Survey {
	/** Anything larger counts as the open air. */
	static final int LARGEST = 4096;
	private static final int[][] SIDES = {{0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, 1, 0}};

	@FunctionalInterface
	public interface Ground {
		Cell at(int x, int y, int z);
	}

	private final Ground ground;
	private final Map<Spot, Cell> known = new HashMap<>();
	/** Every spot looked at, and whether it is indoors. */
	private final Map<Spot, Boolean> indoors = new HashMap<>();
	/** Furniture between two rooms belongs to the first. */
	private final Set<Spot> taken = new HashSet<>();

	private Survey(Ground ground) {
		this.ground = ground;
	}

	/** @param furniture where all of it stands */
	public static List<Room> of(Collection<Spot> furniture, Ground ground) {
		Survey survey = new Survey(ground);
		List<Room> rooms = new ArrayList<>();
		for (Spot piece : furniture) {
			if (survey.cell(piece).isPassable()) {
				survey.explore(piece, rooms);
				continue;
			}
			for (int[] side : SIDES) {
				Spot next = piece.plus(side[0], side[1], side[2]);
				if (survey.cell(next).isPassable()) survey.explore(next, rooms);
			}
		}
		return rooms;
	}

	private Cell cell(Spot spot) {
		return known.computeIfAbsent(spot, s -> ground.at(s.x(), s.y(), s.z()));
	}

	private void explore(Spot start, List<Room> rooms) {
		if (indoors.containsKey(start)) return;
		Set<Spot> inside = new HashSet<>(Set.of(start));
		Map<Spot, Room.Furnishing> furniture = new LinkedHashMap<>();
		Deque<Spot> open = new ArrayDeque<>(List.of(start));
		int floor = 0;
		boolean closed = true;
		while (!open.isEmpty() && closed) {
			Spot spot = open.poll();
			Cell here = cell(spot);
			if (here.isFurniture()) furniture.put(spot, new Room.Furnishing(here, spot, spot));
			if (!cell(spot.plus(0, -1, 0)).isPassable()) floor++;
			for (int[] side : SIDES) {
				Spot next = spot.plus(side[0], side[1], side[2]);
				Cell cell = cell(next);
				if (cell.isPassable()) {
					// It leads to where the sky is.
					if (Boolean.FALSE.equals(indoors.get(next))) closed = false;
					if (inside.add(next)) open.add(next);
				} else if (cell.isFurniture() && !taken.contains(next)) {
					Room.Furnishing found = new Room.Furnishing(cell, next, spot);
					// Beside it is better than above it.
					if (!furniture.containsKey(next) || side[1] == 0 && furniture.get(next).beside().y() != next.y()) furniture.put(next, found);
				}
			}
			if (inside.size() > LARGEST) closed = false;
		}
		boolean room = closed;
		inside.forEach(spot -> indoors.put(spot, room));
		if (!room || furniture.isEmpty()) return;
		taken.addAll(furniture.keySet());
		rooms.add(new Room(List.copyOf(furniture.values()), floor));
	}
}
