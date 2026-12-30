package io.github.gwmandrona.dfworlds.blight;

/** How much of a cursed rain or cloud someone has on them, from 0 to 1. */
public final class Exposure {
	/** What each piece of armor keeps off, what a waxed hood does, and the most that anything can. */
	private static final double PIECE = 0.1, HOOD = 0.55, MOST = 0.95;
	/** Seconds until all of it has worn off by itself, and in water. */
	private static final int WEARS_OFF = 60, WASHES_OFF = 4;
	/** From here on it can be felt, and here it has done its worst. */
	public static final double FELT = 0.5, WORST = 0.95;

	private Exposure() {}

	/** @param pieces of armor, without the hood */
	public static double cover(int pieces, boolean hood) { return Math.min(MOST, pieces * PIECE + (hood ? HOOD : 0)); }

	/** One second in it. */
	public static double more(double before, Harm harm, double cover) { return Math.min(1, before + (1 - cover) / harm.seconds()); }

	/** One second out of it. */
	public static double less(double before, boolean inWater) { return Math.max(0, before - 1.0 / (inWater ? WASHES_OFF : WEARS_OFF)); }
}
