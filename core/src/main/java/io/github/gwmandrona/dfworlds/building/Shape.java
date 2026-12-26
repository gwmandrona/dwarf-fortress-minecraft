package io.github.gwmandrona.dfworlds.building;

/** The form a block is cut to. The side of a {@link Brick} means something else for each. */
public enum Shape {
	/** Furniture shows its front to the side. Trunks point there. */
	FULL,
	/** Rises towards the side. */
	STAIR,
	/** The same upside down. */
	ARCH,
	/** In the lower half. */
	SLAB,
	/** In the upper half. */
	SHELF,
	/** A fence. */
	FENCE,
	/** A thin stone wall. */
	WALL,
	/** An open hatch that hangs on the block at that side, such as a window shutter. */
	SHUTTER,
	/** A closed hatch, hung high or low, with its hinge at that side. */
	LID, BOARD,
	/** The lower half of a door in a wall that faces the side. */
	DOOR,
	/** A gate in a fence, which people walk through towards the side. */
	GATE,
	/** On the wall behind it, with its front to the side. */
	BUTTON,
	/** Lies on the floor. */
	CARPET
}
