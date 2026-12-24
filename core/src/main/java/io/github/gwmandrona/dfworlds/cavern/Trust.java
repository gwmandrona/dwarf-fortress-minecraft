package io.github.gwmandrona.dfworlds.cavern;

/** What a tribe thinks of one player, from -100 to 100. */
public final class Trust {
	public static final int LOWEST = -100;
	public static final int HIGHEST = 100;
	/** From here on they talk and trade. */
	public static final int TRADES = 10;
	/** From here on they fight beside the player, and show their best goods. */
	public static final int FRIEND = 40;
	/** At this or below, they attack on sight. */
	public static final int HOSTILE = -20;

	public static final int HIT = -15;
	public static final int KILLED = -40;
	public static final int ROBBED = -20;
	public static final int TERROR_SLAIN = 30;
	/** For the first trade each day. */
	public static final int TRADED = 2;

	private Trust() {
	}

	public static int change(int trust, int by) {
		return Math.clamp((long) trust + by, LOWEST, HIGHEST);
	}

	/**
	 * What a gift is worth. The first of a day counts in full, the next ones half as much each time, so nobody buys a tribe in
	 * an afternoon.
	 *
	 * @param worth 1 for something plain, 2 for something useful, 3 for their favorite or a treasure
	 * @param today how many gifts they had from this player today
	 */
	public static int gift(int worth, int today) {
		return today > 3 ? 0 : worth * 6 >> today;
	}
}
