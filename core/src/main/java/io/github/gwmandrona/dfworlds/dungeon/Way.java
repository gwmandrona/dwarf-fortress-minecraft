package io.github.gwmandrona.dfworlds.dungeon;

import io.github.gwmandrona.dfworlds.fortress.Side;

/**
 * A passage between two rooms, three blocks wide.
 *
 * @param from   number of the room it leaves, or -1 for the stair
 * @param x      where it goes through the wall of that room
 * @param y      the floor there
 * @param length blocks from there to the wall of the other room, both included
 * @param drop   how much lower the other room is
 */
public record Way(int from, int to, Side side, int x, int y, int z, int length, int drop, Door door) {
	public enum Door {
		OPEN,
		/** Bars that rise for the right answer. */
		RIDDLE,
		/** Bars that rise once the master is gone. */
		MASTER,
		/** A wall that can be broken by hand. */
		HIDDEN
	}

	static final int HEIGHT = 3;

	/** The height of what one stands on, so many blocks from its beginning. */
	public int floor(int step) { return isStair(step) ? y - step + 1 : step == 0 ? y : y - drop; }

	public boolean isStair(int step) { return step > 0 && step <= drop; }

	public int atX(int step, int across) { return x + side.dx() * step + Room.right(side).dx() * across; }

	public int atZ(int step, int across) { return z + side.dz() * step + Room.right(side).dz() * across; }
}
