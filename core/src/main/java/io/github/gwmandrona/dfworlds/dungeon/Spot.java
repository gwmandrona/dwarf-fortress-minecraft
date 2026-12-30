package io.github.gwmandrona.dfworlds.dungeon;

import io.github.gwmandrona.dfworlds.fortress.Side;

/**
 * Something in a dungeon that does more than stand there. The game sees to it once a player comes near.
 *
 * @param side   where its front is
 * @param number tells those of one kind apart: which lever, which trap or which room
 * @param text   what is written on it
 */
public record Spot(Kind kind, int x, int y, int z, Side side, int number, String text) {
	public enum Kind {
		/** Can be read from the stair, before anyone goes down. */
		WARNING,
		/** A carved stone that can be read. */
		TABLET,
		/** Its label is on a sign above it. */
		LEVER,
		/** What was given to the dead. Number is the room. */
		GIFTS,
		/** What was left in a side room. */
		CACHE,
		/** The treasure behind a false wall. */
		SECRET_CACHE,
		/** What everybody comes for. */
		HOARD,
		/** One of the dead who rests here, until somebody takes their gifts. Number is the room. */
		SLEEPER,
		/** Number is the room. */
		GUARD,
		MASTER,
		/** In the floor. */
		STONE_TRAP, WEAPON_TRAP,
		/** In the wall. Shoots at whoever walks past. */
		DART,
		/** Gives way under one's feet. */
		FALSE_FLOOR,
		/** One bar of the gate that a riddle opens. */
		RIDDLE_BAR,
		/** One bar of the gate to the hoard. */
		MASTER_BAR,
		/** One stone of a false wall. */
		CRACK
	}
}
