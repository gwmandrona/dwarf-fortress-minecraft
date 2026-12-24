package io.github.gwmandrona.dfworlds.fortress;

/** What a block means for the shape and the use of a room. */
public enum Cell {
	/** Keeps the air in, whatever it is made of. */
	WALL,
	/** Ends a room, open or not. */
	DOOR,
	OPEN,
	BED,
	/** A stair, which is how Minecraft builders make chairs. */
	SEAT,
	/** A chest or barrel. */
	CHEST,
	STOVE,
	STILL,
	FORGE,
	SAW,
	BENCH,
	/** Where fighters sharpen their weapons. */
	WHETSTONE;

	/** True if the room goes on through it. */
	boolean isPassable() {
		return this == OPEN || this == BED;
	}

	/** True for what gives a room its use. */
	public boolean isFurniture() {
		return ordinal() >= BED.ordinal();
	}
}
