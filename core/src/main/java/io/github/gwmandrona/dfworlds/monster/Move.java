package io.github.gwmandrona.dfworlds.monster;

/** What a legendary monster can do besides its plain blow. Each begins with a warning that everyone can see. */
public enum Move {
	/** A stream of fire from the mouth. */
	FIRE(20, 60, 3, 14, 160),
	/** The dragon spins half around, and its tail hits everyone near. */
	TAIL(14, 28, 0, 3.5, 110),
	/** All heads rise, and then bite one after another. */
	FRENZY(20, 52, 0, 4.5, 170),
	/** Beats its wings at those in front of it. */
	GUST(18, 34, 0, 9, 190),
	/** Comes down from the sky, takes someone along and lets go. It ends when that is done. */
	SNATCH(26, 150, 0, 28, 200),
	/** Both fists on the ground. The shock runs along it, so whoever jumps is safe. */
	SLAM(24, 44, 0, 7, 150),
	/** A tree trunk, all the way around in front. */
	SWEEP(18, 34, 0, 4.5, 120),
	/** Sends one person flying. */
	KICK(12, 26, 0, 3, 90),
	/** Tears a boulder from the ground and throws it. */
	HURL(28, 44, 6, 26, 100),
	/** Left, right, and then both clubs at once. */
	FLURRY(14, 56, 0, 3.5, 140),
	/** Scrapes the ground, and runs straight ahead. */
	CHARGE(26, 66, 5, 20, 140),
	/** After running into a wall. Not something it does on purpose. */
	DAZED(0, 70, 0, 0, 0);

	private final int warning;
	private final int length;
	private final double nearest;
	private final double farthest;
	private final int rest;

	Move(int warning, int length, double nearest, double farthest, int rest) {
		this.warning = warning;
		this.length = length;
		this.nearest = nearest;
		this.farthest = farthest;
		this.rest = rest;
	}

	/** Ticks until it hurts for the first time. */
	public int warning() { return warning; }
	/** Ticks from beginning to end. */
	public int length() { return length; }
	/** How far away its prey has to be, in blocks from the monster's side. */
	public double nearest() { return nearest; }
	public double farthest() { return farthest; }
	/** Ticks until it does this again. */
	public int rest() { return rest; }

	/** The ticks at which the blows of a flurry fall. The last is with both clubs. */
	public static final int[] FLURRY_BLOWS = {14, 26, 44};
	/** Ticks between two bites of a frenzy. */
	public static final int FRENZY_BITE = 10;
}
