package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.curse.Moon;

/** Short words and sizes for the screen during play. */
public final class HudText {
	private static final int SECOND = 20;
	private static final int NOON = 6000, AFTERNOON = 8500, MORNING = 4500, MIDNIGHT = 18_000;

	private HudText() {
	}

	/** Such as "0:45", "12:03" or "2h", for what ends after this many ticks. */
	public static String timeLeft(int ticks) {
		int seconds = Math.max(0, ticks) / SECOND;
		return seconds >= 3600 ? seconds / 3600 + "h" : seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
	}

	/** Such as "85 blocks". */
	public static String distance(double blocks) {
		long rounded = Math.round(blocks);
		return rounded + (rounded == 1 ? " block" : " blocks");
	}

	/** The time of day in one word. */
	public static String timeOfDay(long clock) {
		long time = Math.floorMod(clock, (long) Moon.DAY);
		return time >= Moon.DAWN ? "Dawn" : time < MORNING ? "Morning" : time < AFTERNOON - (AFTERNOON - NOON) / 2 ? "Noon"
			: time < Moon.DUSK - 1500 ? "Afternoon" : time < Moon.DUSK + 1000 ? "Dusk" : time < MIDNIGHT ? "Night" : "Late night";
	}

	/** For someone who turns into a beast when the moon is full. */
	public static String untilFullMoon(long clock) {
		if (Moon.isFullNow(clock)) {
			return "Until dawn";
		}
		long nights = Moon.day(clock + Moon.untilFull(clock)) - Moon.day(clock);
		return nights == 0 ? "Full moon tonight" : nights == 1 ? "Full moon tomorrow night" : "Full moon in " + nights + " nights";
	}

	/**
	 * How large small print is, so that each of its pixels still covers whole pixels of the screen.
	 *
	 * @param guiScale how many pixels of the screen one pixel of the interface covers
	 */
	public static float smallPrint(int guiScale) {
		return guiScale < 3 ? 1 : (float) Math.floor(guiScale * 0.75) / guiScale;
	}
}
