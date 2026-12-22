package io.github.gwmandrona.dfworlds.story;

/** Directions in words. */
public final class Compass {
	private static final String[] NAMES = {"east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"};

	private Compass() {}

	/** Takes block offsets, where x grows to the east and z to the south. */
	public static String describe(int dx, int dz) {
		double distance = Math.hypot(dx, dz);
		if (distance < 48) return "right here";
		int octant = Math.floorMod(Math.round(Math.atan2(dz, dx) / (Math.PI / 4)), 8);
		long rounded = distance < 1000 ? Math.round(distance / 50) * 50 : Math.round(distance / 100) * 100;
		return "about " + rounded + " blocks to the " + NAMES[octant];
	}
}
