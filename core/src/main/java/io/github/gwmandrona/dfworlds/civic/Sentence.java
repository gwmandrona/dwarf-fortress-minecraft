package io.github.gwmandrona.dfworlds.civic;

/**
 * What a court asks for. The player picks one of the three, so nobody is stuck for want of emeralds.
 *
 * @param fine   in emeralds, or 0 where there is blood that money cannot pay for
 * @param days   in the cells
 * @param blows  of the hammer, each a heart of damage
 */
public record Sentence(int fine, int days, int blows) {
	private static final int LONGEST = 3;
	private static final int MOST_BLOWS = 8;

	public static Sentence of(Docket docket) {
		int gravity = docket.gravity();
		// Lying to the court makes it half as bad again.
		if (docket.plea() == Docket.Plea.DENIED_AND_CONVICTED) gravity = Math.ceilDiv(gravity * 3, 2);
		return new Sentence(docket.hasMurder() ? 0 : Math.min(gravity * 3, 48), Math.clamp(Math.ceilDiv(gravity, 4), 1, LONGEST),
			Math.min(1 + gravity, MOST_BLOWS));
	}

	/**
	 * The chance to be believed when denying it all. Every charge has a witness, so it is never good.
	 *
	 * @param persuader the bonus of the player's skill, from 0 to 0.5
	 * @param standing  what the people think of the player, from -100 to 100
	 */
	public static double doubt(Docket docket, double persuader, int standing) {
		return Math.clamp(0.3 + persuader + standing / 400.0 - docket.gravity() * 0.03, 0.05, 0.75);
	}

	/**
	 * What people think of the player once it is served. Half of the lost trust comes back, and it always ends their
	 * enmity, or nobody could ever go home.
	 */
	public static int standingAfter(int before, Docket docket) {
		return Math.max(before, Math.max(PARDONED, before + docket.cost() / 2));
	}

	/** Distrusted, with room for one small crime before they are enemies again. */
	static final int PARDONED = -30;
}
