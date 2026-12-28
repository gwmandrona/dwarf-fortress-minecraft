package io.github.gwmandrona.dfworlds.loot;

import java.util.random.RandomGenerator;

/**
 * How often enemies carry something worth having. The chance of an exciting find grows with the time a player has been
 * fighting without one, so that it comes about once an hour or a little more often, for the lucky and the unlucky.
 */
public final class Odds {
	/** Chance of an exciting find on an ordinary enemy, right after the last one, and how much it grows with every hour. */
	private static final double EXCITING = 0.007, PER_HOUR = 0.04;
	private static final double LIKELIEST = 0.5;
	/** Chance of a fine one. */
	private static final double FINE = 0.04;
	/** Enemies this strong always have something. */
	private static final double GREAT = 12;
	/** From here on, better finds are likelier. */
	private static final double STRONG = 3;
	/** Shares of the exciting ones, for ordinary, strong and great enemies. The rest is merely rare. */
	private static final double[] STORIED = {0.17, 0.3, 0.65}, UNIQUE = {0.03, 0.08, 0.35};
	/** So many kills in the same place are nothing unusual. After that, there is less and less to find. */
	private static final int CROWD = 15;
	/** Ordinary health of an enemy. */
	private static final double HEALTH = 20;
	private static final double WEAKEST = 0.5, STRONGEST = 8, TAME = 0.08, NAMED = 2.5;
	/** Time between two kills that still counts as fighting or looking for a fight, in ticks. */
	private static final int PAUSE = 4 * 60 * 20;
	private static final double HOUR = 72_000;

	private Odds() {
	}

	/**
	 * How much an enemy counts. An ordinary zombie is 1.
	 *
	 * @param dangerous false for animals that hurt nobody
	 * @param named     true for someone history knows
	 * @param great     true for beasts of legend
	 */
	public static double strength(double health, boolean dangerous, boolean named, boolean great) {
		if (great) {
			return GREAT;
		}
		double strength = Math.clamp(health / HEALTH, WEAKEST, STRONGEST);
		return !dangerous ? TAME * Math.min(1, strength) : named ? strength * NAMED : strength;
	}

	/** Ticks of active play since the last kill. Whoever rests or builds for an hour does not gain an hour's luck. */
	public static int active(long since) {
		return (int) Math.clamp(since, 0, PAUSE);
	}

	/** Less than 1 where somebody kills one enemy after the other in the same spot. @param kills those of the last ten minutes nearby */
	public static double share(int kills) {
		return kills <= CROWD ? 1 : Math.pow(CROWD / (double) kills, 1.5);
	}

	/** @param active ticks of play since the last exciting find */
	static double exciting(double strength, long active, double share) {
		return strength >= GREAT ? 1 : Math.min(LIKELIEST, strength * share * (EXCITING + PER_HOUR * active / HOUR));
	}

	/** What an enemy had, or null for nothing. */
	public static Tier roll(double strength, long active, double share, RandomGenerator random) {
		if (random.nextDouble() < exciting(strength, active, share)) {
			return exciting(strength, random);
		}
		return random.nextDouble() < Math.min(LIKELIEST, FINE * strength * share) ? Tier.FINE : null;
	}

	/** One of the better tiers. */
	public static Tier exciting(double strength, RandomGenerator random) {
		int step = strength >= GREAT ? 2 : strength >= STRONG ? 1 : 0;
		double roll = random.nextDouble();
		return roll < UNIQUE[step] ? Tier.UNIQUE : roll < UNIQUE[step] + STORIED[step] ? Tier.STORIED : Tier.RARE;
	}

	/** Copper in the pockets of somebody who has any. Most have none. */
	public static int pocket(double strength, double share, RandomGenerator random) {
		if (random.nextDouble() >= 0.6 * share) {
			return 0;
		}
		return (int) Math.round(strength * (2 + random.nextInt(7)));
	}
}
