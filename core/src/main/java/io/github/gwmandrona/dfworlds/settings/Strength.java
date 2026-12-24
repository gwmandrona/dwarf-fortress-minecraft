package io.github.gwmandrona.dfworlds.settings;

import java.util.Locale;

/** How much of a danger there is in a world, for dangers that are not turned off. */
public enum Strength {
	LOW(0.5, 2 / 3.0),
	USUAL(1, 1),
	HIGH(2, 1.5);

	private final double rate;
	private final double crowd;

	Strength(double rate, double crowd) {
		this.rate = rate;
		this.crowd = crowd;
	}

	/** How often it comes, compared with the usual. */
	public double rate() { return rate; }

	/** The chance of something that usually has this chance. */
	public double odds(double usual) { return Math.min(1, usual * rate); }

	/** How many come where this many usually would. */
	public int crowd(int usual) { return usual <= 0 ? 0 : Math.max(1, (int) Math.round(usual * crowd)); }

	/** As typed in the game rule command. */
	@Override
	public String toString() { return name().toLowerCase(Locale.ROOT); }
}
