package io.github.gwmandrona.dfworlds.story;

/** Directions in words. */
public final class Compass {
	private static final String[] NAMES = {"east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"};

	private Compass() {}

	/** Takes block offsets, where x grows to the east and z to the south. */
	public static String describe(int dx, int dz) {
		double distance = Math.hypot(dx, dz);
		if (distance < 48) return "right here";
		long rounded = distance < 1000 ? Math.round(distance / 50) * 50 : Math.round(distance / 100) * 100;
		return "about " + rounded + " blocks to the " + name(dx, dz);
	}

	/** For finding someone in the same town, where {@link #describe} only says "right here". */
	public static String nearby(int dx, int dz) {
		long distance = Math.round(Math.hypot(dx, dz));
		return distance < 5 ? "right here" : distance + " steps to the " + name(dx, dz);
	}

	/** Such as "south-east". */
	public static String toward(int dx, int dz) { return name(dx, dz); }

	private static String name(int dx, int dz) {
		return NAMES[Math.floorMod(Math.round(Math.atan2(dz, dx) / (Math.PI / 4)), 8)];
	}
}
