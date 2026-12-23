package io.github.gwmandrona.dfworlds.curse;

/** The moon as Minecraft counts it: full on the first night of every eight. */
public final class Moon {
	public static final int DAY = 24_000;
	private static final int MONTH = 8;
	/** From here on, people can go to bed. */
	public static final int DUSK = 12_500;
	public static final int DAWN = 23_000;

	private Moon() {
	}

	public static long day(long clock) {
		return Math.floorDiv(clock, (long) DAY);
	}

	/** The very first night of a world is left in peace, although its moon is full. */
	public static boolean isFullOn(long day) {
		return day > 0 && day % MONTH == 0;
	}

	public static boolean isNight(long clock) {
		long time = Math.floorMod(clock, (long) DAY);
		return time >= DUSK && time < DAWN;
	}

	/** True from dusk to dawn of a night with a full moon. */
	public static boolean isFullNow(long clock) {
		return isNight(clock) && isFullOn(day(clock));
	}

	/** Ticks until the next dusk that brings a full moon. */
	public static long untilFull(long clock) {
		long day = day(clock);
		while (!isFullOn(day) || day * DAY + DUSK <= clock) {
			day++;
		}
		return day * DAY + DUSK - clock;
	}
}
