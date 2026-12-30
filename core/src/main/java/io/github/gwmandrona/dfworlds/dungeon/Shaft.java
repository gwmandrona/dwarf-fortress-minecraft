package io.github.gwmandrona.dfworlds.dungeon;

/**
 * The way down from the building: a flight of steps, and then a stair that winds around a pillar as deep as it has to.
 *
 * @param sides how many sides of the pillar it goes down
 * @param steps on each of them
 */
public record Shaft(int sides, int steps) {
	/** Steps of the first flight. */
	public static final int FLIGHT = 8;
	/** From the middle of the winding stair to its walls, not counted. */
	public static final int HALF = 3;
	/** Its middle, north of the building's. */
	public static final int MIDDLE = 11;
	/** Where its far wall is. */
	static final int END = MIDDLE + HALF + 1;
	/** The first step goes down here, south of the middle. */
	public static final int FIRST = 2;
	private static final int LAPS = 4;

	/** Blocks from the floor of the building to that of the first room. */
	public int depth() { return FLIGHT + sides * steps; }

	/** The shortest one that goes at least so deep, or null if that is too far. */
	static Shaft to(int depth) {
		Shaft best = null;
		for (int lap = 0; lap < LAPS; lap++) {
			for (int steps = lap == 0 ? 0 : 1; steps <= 3; steps++) {
				Shaft shaft = new Shaft(1 + 4 * lap, steps);
				if (shaft.depth() >= depth && (best == null || shaft.depth() < best.depth())) best = shaft;
			}
		}
		return best;
	}
}
