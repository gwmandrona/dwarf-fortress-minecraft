package io.github.gwmandrona.dfworlds.living;

/** What it takes for people with power to share it with a player. */
public final class Favor {
	/** Standing from which a ruler takes somebody into service. */
	public static final int SERVICE = 25;
	/** For somebody who wants to rule after them, and for somebody whom they prefer to their own child. */
	public static final int HEIR = 80, OWN_CHILD = 95, HEIR_FIEFS = 2;
	/** Support from which the leader of a town risks their neck for a player, and what a gift adds to it. */
	public static final int BACKING = 30, GIFT = 15;
	/** Emeralds that such a gift takes. */
	public static final int GIFT_COST = 24;
	private static final int[] STANDING = {40, 60, 80}, RENOWN = {10, 25, 45};

	private Favor() {
	}

	/** Why a ruler gives no land, or an empty string if they do. @param fiefs how much the player has already */
	public static String againstLand(int fiefs, int standing, int renown) {
		if (fiefs >= Reign.MOST_FIEFS) return "You hold more land than anyone in my realm. Leave some for the others.";
		if (standing < STANDING[fiefs]) return fiefs == 0 ? "Land is for those my people love. Do more for them, and ask again." : "You have land. Before I give you more, show me that my people are better off for it.";
		if (renown < RENOWN[fiefs]) return "Who would bow to a name they have never heard? Slay a beast, or save a town. Then ask again.";
		return "";
	}

	/**
	 * How much the leader of a town wants a player on the throne. See {@link #BACKING}.
	 *
	 * @param credit     what the town owes them, as in {@link io.github.gwmandrona.dfworlds.legend.Legend#credit}
	 * @param persuasion how well they talk, from 0 to 1
	 */
	public static int support(int credit, int standing, double persuasion, boolean gift) {
		return Math.min(30, credit * 4) + (standing - 40) / 2 + (int) Math.round(persuasion * 15) + (gift ? GIFT : 0);
	}
}
