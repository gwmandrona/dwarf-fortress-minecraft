package io.github.gwmandrona.dfworlds.travel;

/** Minecraft's time in words. An hour is 1,000 ticks, and a day begins at sunrise. */
public final class Hours {
	private static final int HOUR = 1000;
	private static final int DAY = 24 * HOUR;

	private Hours() {
	}

	public static String duration(int ticks) {
		if (ticks < HOUR * 3 / 4) return "less than an hour";
		long hours = Math.round(ticks / (double) HOUR);
		if (hours < 24) return "about " + hours + (hours == 1 ? " hour" : " hours");
		long halves = Math.round(ticks / (DAY / 2.0));
		if (halves == 2) return "about a day";
		return "about " + halves / 2 + (halves % 2 == 0 ? " days" : halves == 3 ? " day and a half" : " and a half days");
	}

	/** Such as "in the evening". Takes the ticks on the clock, however many days that is. */
	public static String partOfDay(long clock) {
		long time = Math.floorMod(clock, (long) DAY);
		if (time >= 22_500 || time < 500) return "at dawn";
		if (time < 5000) return "in the morning";
		if (time < 7000) return "around noon";
		if (time < 11_000) return "in the afternoon";
		return time < 13_500 ? "in the evening" : "at night";
	}
}
