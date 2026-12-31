package io.github.gwmandrona.dfworlds.guild;

/** How much a town talks about thefts. It makes people watch, and guards look into pockets. */
public final class Heat {
	public static final int SEEN = 40, UNSEEN = 8, POCKET = 4;
	/** From here on, guards search whoever carries what was stolen in their town. */
	public static final int SEARCH = 25;
	public static final int MOST = 100;
	/** What it loses every day. */
	private static final int COOLS = 10;

	private Heat() {}

	/** @param quick true for those whom towns forget twice as fast */
	public static int after(int heat, long days, boolean quick) { return (int) Math.max(0, heat - days * COOLS * (quick ? 2 : 1)); }

	/** Blocks from which people notice a theft. @param light from 0 to 15, where the thief is @param secret true for those who know {@link Secret#SOFT_STEPS} */
	public static double sight(double usual, int heat, boolean sneaking, int light, boolean secret) {
		double sight = usual;
		if (sneaking) sight *= (0.35 + 0.65 * light / 15) * (secret ? 0.5 : 1);
		// Whoever stands right there sees it in any case.
		return Math.max(3, sight * (1 + 0.5 * Math.min(heat, MOST) / MOST));
	}

	/** Silver for which the guild makes a town forget. */
	public static int price(int heat) { return Math.max(1, (heat + 7) / 8); }

	public static String words(int heat) {
		return heat == 0 ? "Nobody talks about thefts." : heat < SEARCH ? "Some people have begun to lock their doors." : heat < 60 ? "Guards look into pockets." : "The whole town is looking for a thief.";
	}
}
