package io.github.gwmandrona.dfworlds.ui;

/** Where things belong on the compass, a strip that shows the half of the world in front of the player. */
public final class CompassStrip {
	/** How many degrees fit between the middle and either end. */
	public static final double REACH = 90;

	private CompassStrip() {
	}

	/**
	 * How far to turn to face something, in degrees from -180 to 180. Positive is to the right.
	 *
	 * @param yaw as Minecraft has it: 0 faces south, 90 faces west
	 * @param dx  blocks to the east
	 * @param dz  blocks to the south
	 */
	public static double turn(double yaw, double dx, double dz) {
		return wrap(Math.toDegrees(Math.atan2(-dx, dz)) - yaw);
	}

	public static double wrap(double degrees) {
		double turned = (degrees % 360 + 360) % 360;
		return turned >= 180 ? turned - 360 : turned;
	}

	/** Pixels right of the middle. Whatever is behind the player stays at the end that is the shorter way around. */
	public static int offset(double turn, int half) {
		return (int) Math.round(Math.clamp(turn / REACH, -1, 1) * half);
	}

	public static boolean isBeside(double turn) {
		return Math.abs(turn) > REACH;
	}
}
