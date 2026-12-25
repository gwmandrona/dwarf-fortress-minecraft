package io.github.gwmandrona.dfworlds.army;

/** Numbers for armies on the road: how many soldiers a player sees, what a loss means, and when an army has had enough. */
public final class Ranks {
	/** An army with no more than this share of its soldiers left is beaten. */
	public static final double BROKEN = 0.35;
	private static final int FEWEST = 6, MOST = 12;
	/** So many people stand behind each soldier after the first few. */
	private static final int PER_BODY = 15;
	private static final int SCOUTED = 25;
	private static final int BASE_PAY = 6, PAY_PER_KILL = 2, SCOUT_PAY = 3, MOST_PAY = 32;

	private Ranks() {}

	/** How many soldiers stand for an army of this size. */
	public static int bodies(int size) { return Math.clamp(FEWEST + size / PER_BODY, FEWEST, MOST); }

	/** What is left of an army after some of the soldiers that stand for it fell. Never less than one. */
	public static int left(int size, int bodies, int fallen) {
		return bodies <= 0 ? size : Math.max(1, (int) Math.round(size * (1 - Math.min(1, (double) fallen / bodies))));
	}

	public static boolean isBroken(int size, int mustered) { return size <= mustered * BROKEN; }

	/** An army that knows its enemy fights better, up to a point. */
	public static int scouted(int edge) { return Math.min(150, edge + SCOUTED); }

	/** An army whose enemy knows that it comes fights worse. */
	public static int foreseen(int edge) { return Math.max(50, edge - SCOUTED); }

	/** Emeralds for someone who fought for an army until the end. */
	public static int pay(int kills, boolean scouted) { return Math.min(MOST_PAY, BASE_PAY + kills * PAY_PER_KILL + (scouted ? SCOUT_PAY : 0)); }

	/** How strong an army looks to someone who asks. */
	public static String describe(int size, int mustered) {
		String count = size < 20 ? "a small band" : size < 60 ? "some " + size / 10 * 10 + " strong" : size < 200 ? "about " + size / 20 * 20 + " strong" : "more than " + size / 100 * 100 + " strong";
		return size < mustered * 0.7 ? count + ", and we were more" : count;
	}
}
