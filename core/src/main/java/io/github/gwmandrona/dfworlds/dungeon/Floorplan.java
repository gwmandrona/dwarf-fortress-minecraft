package io.github.gwmandrona.dfworlds.dungeon;

import io.github.gwmandrona.dfworlds.dungeon.Room.Form;
import io.github.gwmandrona.dfworlds.dungeon.Room.Role;
import io.github.gwmandrona.dfworlds.fortress.Side;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Puts rooms and passages next to each other below the ground, so that none cuts through another. The stair comes down into the first room from the south. */
final class Floorplan {
	/** Where the stair ends, from the middle of the building above. */
	static final int START = -Shaft.END;
	private static final int TRIES = 24, APART = 1;

	/**
	 * A room that is wanted.
	 *
	 * @param after number of the wanted room it is reached from
	 * @param turn  1 for its right, -1 for its left, 0 for anywhere
	 * @param at    how far along that side, if there is a turn
	 */
	record Wanted(Role role, Form form, int across, int along, int height, int after, Way.Door door, int turn, int at, int figure) {
		Wanted(Role role, Form form, int across, int along, int height, int after) { this(role, form, across, along, height, after, Way.Door.OPEN, 0, 0, -1); }

		Wanted behind(Way.Door door) { return new Wanted(role, form, across, along, height, after, door, turn, at, figure); }

		Wanted beside(int turn, int at, int figure) { return new Wanted(role, form, across, along, height, after, door, turn, at, figure); }
	}

	private record Box(int minX, int minZ, int maxX, int maxZ) {
		static Box of(int x0, int z0, int x1, int z1) { return new Box(Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1)); }

		boolean touches(Box o) { return minX <= o.maxX + APART && o.minX <= maxX + APART && minZ <= o.maxZ + APART && o.minZ <= maxZ + APART; }
	}

	final List<Room> rooms = new ArrayList<>();
	final List<Way> ways = new ArrayList<>();
	private final List<Box> taken = new ArrayList<>();
	private final Random random;
	private final boolean rough;

	private Floorplan(Random random, boolean rough) {
		this.random = random;
		this.rough = rough;
		taken.add(Box.of(-Shaft.HALF - 1, START + 1, Shaft.HALF + 1, 3));
	}

	/** Heights are from the end of the stair. Null if there was no room for all of them this time. */
	static Floorplan of(List<Wanted> wanted, Random random, boolean rough) {
		Floorplan plan = new Floorplan(random, rough);
		for (Wanted room : wanted) if (!plan.add(room)) return null;
		return plan;
	}

	private boolean add(Wanted wanted) {
		if (rooms.isEmpty()) return add(wanted, -1, Side.NORTH, 0, 0, START, 0, 3);
		Room from = rooms.get(wanted.after());
		boolean fixed = wanted.turn() != 0;
		for (int i = 0; i < TRIES; i++) {
			int turn = fixed ? wanted.turn() : switch (random.nextInt(5)) { case 0, 1 -> 1; case 2, 3 -> -1; default -> 0; };
			Side side = turn == 0 ? from.way() : turn > 0 ? from.right() : from.right().opposite();
			int far = (turn == 0 ? from.along() : from.across()) + 1, room = (turn == 0 ? from.across() : from.along()) - 2;
			boolean straight = from.form() == Form.ROUND || from.form() == Form.ROUGH || from.role() == Role.LABYRINTH;
			int at = straight ? 0 : fixed ? wanted.at() : random.nextInt(2 * room + 1) - room;
			int x = turn == 0 ? from.atX(at, far) : from.atX(turn * far, at), z = turn == 0 ? from.atZ(at, far) : from.atZ(turn * far, at);
			int drop = fixed || wanted.door() == Way.Door.HIDDEN || random.nextInt(5) < 2 ? 0 : 2 + random.nextInt(3);
			if (add(wanted, wanted.after(), side, x, from.y(), z, drop, fixed ? 3 : 4 + drop + random.nextInt(5))) return true;
		}
		return false;
	}

	private boolean add(Wanted wanted, int from, Side side, int x, int y, int z, int drop, int length) {
		Way way = new Way(from, rooms.size(), side, x, y, z, length, drop, wanted.door());
		boolean straight = wanted.form() == Form.ROUND || wanted.form() == Form.ROUGH || wanted.role() == Role.LABYRINTH || from < 0;
		int shift = straight ? 0 : random.nextInt(2 * wanted.across() - 3) - wanted.across() + 2;
		int far = length + wanted.along();
		Room room = new Room(wanted.role(), wanted.form(), way.atX(far, shift), y - drop, way.atZ(far, shift), wanted.across(), wanted.along(), wanted.height(), side, wanted.figure());
		Box space = Box.of(room.x() - room.reachX() - 1, room.z() - room.reachZ() - 1, room.x() + room.reachX() + 1, room.z() + room.reachZ() + 1);
		// Between both walls, which belong to the rooms.
		Box passage = Box.of(way.atX(1 + APART, -2), way.atZ(1 + APART, -2), way.atX(length - 2 - APART, 2), way.atZ(length - 2 - APART, 2));
		boolean isLong = length > 2 + 2 * APART;
		for (int i = 0; i < taken.size(); i++) {
			if (taken.get(i).touches(space) && !(from < 0 && i == 0) || isLong && taken.get(i).touches(passage)) return false;
		}
		taken.add(space);
		if (isLong) taken.add(passage);
		rooms.add(room);
		ways.add(way);
		return true;
	}

	/** Such places have uneven walls. */
	boolean isRough() { return rough; }
}
