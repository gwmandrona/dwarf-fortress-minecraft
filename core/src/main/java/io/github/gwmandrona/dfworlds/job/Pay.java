package io.github.gwmandrona.dfworlds.job;

/** What work brings, in copper. */
public final class Pay {
	/** For goods, the part of their worth that an employer gives. A trading hall gives a third. */
	private static final double GOODS = 0.6;
	/**
	 * Goods and labor together never bring much more than the goods cost in a hall, or people would only carry things from
	 * one counter to the next. A higher rank may earn a little more, and
	 * very cheap things still pay for the labor. This does not matter for what people make, because nobody orders many of it.
	 */
	private static final double MOST = 0.95, MOST_PER_RANK = 0.05;
	/** For each step above ordinary, when a player made something themselves. */
	private static final double QUALITY = 0.2;

	private Pay() {
	}

	/**
	 * What an employer offers.
	 *
	 * @param worth what a trading hall asks for one of the things, or 0 if there are none
	 * @param need  from {@link Openings#need}
	 */
	public static int of(Draft draft, double worth, Rank rank, double need) {
		double labor = draft.labor() * rank.pay() * need;
		if (!draft.isForGoods()) {
			return (int) Math.round(labor);
		}
		double full = worth * draft.count();
		if (draft.kind() == Kind.CRAFT) {
			return (int) Math.round(full * GOODS * need + labor);
		}
		return (int) Math.round(Math.max(labor, Math.min(full * GOODS * need + labor, full * (MOST + MOST_PER_RANK * rank.ordinal()))));
	}

	/** For a letter, by how far it goes. The first few steps are free. */
	public static int errand(int labor, int blocks, int copperPerHundred) {
		return labor + Math.max(0, blocks) / 100 * copperPerHundred;
	}

	/** More for good work. @param steps above ordinary, from 0 to 5 */
	public static int forQuality(int pay, int steps) {
		return (int) Math.round(pay * QUALITY * Math.clamp(steps, 0, 5));
	}

	/** What is left of the pay for a tavern keeper whose guests were not all happy. */
	public static int forService(int pay, int happy, int guests) {
		return guests <= 0 ? 0 : (int) Math.round(pay * (double) Math.clamp(happy, 0, guests) / guests);
	}
}
