package io.github.gwmandrona.dfworlds.dungeon;

import io.github.gwmandrona.dfworlds.fortress.Side;

/**
 * One room. Its own coordinates run across from left to right and along from its entrance to its far end, both from the middle.
 *
 * @param x      its middle, from the middle of the building above
 * @param y      its floor, from the floor of the building above
 * @param across half of what is free from left to right
 * @param along  half of what is free from the entrance to the far end
 * @param height free blocks between floor and ceiling
 * @param way    where one looks who comes in
 * @param figure who lies in it, or -1
 */
public record Room(Role role, Form form, int x, int y, int z, int across, int along, int height, Side way, int figure) {
	public enum Form { SQUARE, PILLARS, ROUND, ROUGH }

	public enum Role {
		/** The first room, where one still can turn back. */
		FOYER,
		/** What there is to know about the dead is carved into its walls. */
		GALLERY,
		/** Crypts lie on both sides. */
		NAVE, CRYPT,
		TRAPS,
		/** Only some stones of its floor hold. */
		STEPS,
		/** Levers beside a gate. */
		RIDDLE,
		GUARDS, SHRINE, STORE,
		/** Behind a wall that is not what it seems. */
		SECRET,
		LABYRINTH,
		/** Where bones lie. */
		LARDER,
		MASTER, HOARD
	}

	public static Side right(Side way) {
		return switch (way) {
			case NORTH -> Side.EAST;
			case EAST -> Side.SOUTH;
			case SOUTH -> Side.WEST;
			default -> Side.NORTH;
		};
	}

	public Side right() { return right(way); }

	public int atX(int across, int along) { return x + right().dx() * across + way.dx() * along; }

	public int atZ(int across, int along) { return z + right().dz() * across + way.dz() * along; }

	/** Half of what is free from west to east. */
	public int reachX() { return way.dx() == 0 ? across : along; }

	public int reachZ() { return way.dx() == 0 ? along : across; }

	/** True for a place where one can stand, from its own middle. */
	public boolean isInside(int across, int along) {
		if (Math.abs(across) > this.across || Math.abs(along) > this.along) return false;
		if (form != Form.ROUND && form != Form.ROUGH) return true;
		double a = across / (this.across + 0.5), b = along / (this.along + 0.5);
		return a * a + b * b <= 1;
	}

	/** Free blocks below its floor. */
	public int pit() { return role == Role.STEPS ? 4 : 0; }

	/** True within its walls, floor and ceiling, or so far around them. */
	public boolean contains(double atX, double atY, double atZ, double margin) {
		return Math.abs(atX - x) <= reachX() + margin && Math.abs(atZ - z) <= reachZ() + margin && atY >= y - pit() - margin && atY <= y + height + 1 + margin;
	}
}
