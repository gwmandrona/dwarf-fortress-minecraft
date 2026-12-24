package io.github.gwmandrona.dfworlds.fortress;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * A closed room that a player built.
 *
 * @param floor how many blocks of it can be stood on, or slept on
 */
public record Room(List<Furnishing> furniture, int floor) {
	/** @param beside a free spot next to it, or its own if people can be in it */
	public record Furnishing(Cell kind, Spot at, Spot beside) {
	}

	private static final int HALL_SEATS = 4;
	private static final int HALL_FLOOR = 20;

	public Room {
		furniture = List.copyOf(furniture);
	}

	public int count(Cell kind) {
		return (int) furniture.stream().filter(f -> f.kind() == kind).count();
	}

	public List<Furnishing> all(Cell kind) {
		return furniture.stream().filter(f -> f.kind() == kind).toList();
	}

	public Set<RoomUse> uses() {
		Set<RoomUse> uses = EnumSet.noneOf(RoomUse.class);
		if (count(Cell.STOVE) > 0) uses.add(RoomUse.KITCHEN);
		if (count(Cell.STILL) > 0) uses.add(RoomUse.BREWERY);
		if (count(Cell.FORGE) > 0) uses.add(RoomUse.SMITHY);
		if (count(Cell.SAW) > 0) uses.add(RoomUse.MASONRY);
		if (count(Cell.BENCH) > 0) uses.add(RoomUse.CARPENTRY);
		if (count(Cell.WHETSTONE) > 0) uses.add(RoomUse.BARRACKS);
		int beds = count(Cell.BED);
		// Nobody sleeps well next to an anvil.
		if (beds == 1 && uses.isEmpty()) uses.add(RoomUse.BEDROOM);
		else if (beds > 0) uses.add(RoomUse.DORMITORY);
		// A chest beside a bed is somebody's own.
		else if (count(Cell.CHEST) > 0) uses.add(RoomUse.STORE);
		if (count(Cell.SEAT) >= HALL_SEATS && floor >= HALL_FLOOR) uses.add(RoomUse.HALL);
		return uses;
	}

	/** The piece of furniture that this use of the room is about. */
	public List<Furnishing> placesFor(RoomUse use) {
		return all(switch (use) {
			case HALL -> Cell.SEAT;
			case BEDROOM, DORMITORY -> Cell.BED;
			case STORE -> Cell.CHEST;
			case KITCHEN -> Cell.STOVE;
			case BREWERY -> Cell.STILL;
			case SMITHY -> Cell.FORGE;
			case MASONRY -> Cell.SAW;
			case CARPENTRY -> Cell.BENCH;
			case BARRACKS -> Cell.WHETSTONE;
		});
	}
}
