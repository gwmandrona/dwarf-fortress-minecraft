package io.github.gwmandrona.dfworlds.building;

import io.github.gwmandrona.dfworlds.fortress.Side;

/**
 * One block of a building.
 *
 * @param joints for fences, thin walls and panes, the sides they join: 1 north, 2 east, 4 south, 8 west, and 16 if a
 *               thin wall is thick in the middle. For stairs, 0 is straight, 1 and 2 turn inwards to the left and right, and 3 and 4 outwards.
 */
public record Brick(Stuff stuff, Shape shape, Side side, int joints) {
	public static final Brick AIR = of(Stuff.AIR);

	public static Brick of(Stuff stuff) { return new Brick(stuff, Shape.FULL, Side.SOUTH, 0); }

	public static Brick of(Stuff stuff, Shape shape) { return new Brick(stuff, shape, Side.SOUTH, 0); }

	public static Brick of(Stuff stuff, Side side) { return new Brick(stuff, Shape.FULL, side, 0); }

	public static Brick of(Stuff stuff, Shape shape, Side side) { return new Brick(stuff, shape, side, 0); }

	public boolean isAir() { return stuff == Stuff.AIR; }

	/** True if it fills its whole block, so that lamps hang from it and beds stand on it. */
	public boolean isSolid() { return stuff.solid && shape == Shape.FULL && stuff != Stuff.LEAVES; }

	boolean isStair() { return shape == Shape.STAIR || shape == Shape.ARCH; }

	Brick joined(int joints) { return joints == this.joints ? this : new Brick(stuff, shape, side, joints); }
}
