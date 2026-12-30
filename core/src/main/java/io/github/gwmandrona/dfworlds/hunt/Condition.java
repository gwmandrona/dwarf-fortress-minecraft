package io.github.gwmandrona.dfworlds.hunt;

/** What a dead beast is still good for. That depends on how it died. */
public enum Condition {
	RUINED("Ruined", 1, 0.05), TORN("Torn", 2, 0.2), GOOD("Good", 3, 0.35), FLAWLESS("Flawless", 4, 0.55);

	private static final double GREAT = 100;
	private static final double BLOW = 8, LEAST = 2;

	private final String title;
	private final int cuts;
	private final double luck;

	Condition(String title, int cuts, double luck) {
		this.title = title;
		this.cuts = cuts;
		this.luck = luck;
	}

	public String title() { return title; }
	/** How many parts there are to take. Great beasts have twice as many. */
	public int cuts(double health) { return health >= GREAT ? 2 * cuts : cuts; }
	/** The chance to get its finest part without spoiling it, before skill and knowledge add to it. */
	public double luck() { return luck; }

	/** One worse, for those who cut it up with a sword. */
	public Condition worse() { return values()[Math.max(0, ordinal() - 1)]; }

	/**
	 * @param health   what it had when it was well
	 * @param blows    how many times it was hit. A few good ones leave more than many small ones.
	 * @param opening  true if the last one hit it where it was open
	 */
	public static Condition of(double health, int blows, boolean burned, boolean blasted, boolean poisoned, boolean opening) {
		double usual = Math.max(LEAST, health / BLOW), score = 85 - 50 * Math.max(0, blows - usual) / usual;
		if (burned) score -= 45;
		if (blasted) score -= 60;
		if (poisoned) score -= 15;
		if (opening) score += 20;
		// Whatever falls to half as many blows as usual was hit well.
		if (blows <= usual / 2) score += 15;
		return score >= 95 ? FLAWLESS : score >= 60 ? GOOD : score >= 30 ? TORN : RUINED;
	}
}
