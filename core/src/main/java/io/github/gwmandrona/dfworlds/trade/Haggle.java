package io.github.gwmandrona.dfworlds.trade;

/**
 * What a hall asks and pays. Amounts are in copper, and those with fractions are only rounded once for a whole trade.
 *
 * <p>In any one town the most that a trader ever pays for a thing is below the least that any of them ever asks for it, so
 * nobody grows rich by carrying goods from one stall to the next.
 */
public final class Haggle {
	/** What a player gets of a thing's worth. */
	static final double SHARE = 1 / 3.0;
	/** The best that a skilled haggler can do each way. */
	static final double HAGGLE = 0.1;
	/** So much a hall takes from one player in a day before it pays half as much for more. Traders in small places are poorer. */
	private static final double HALL_PURSE = 100, SMALL_PURSE = 40;

	/** How the town is off for a kind of goods. */
	public enum Supply {
		USUAL(1, 1), SHORT(2, 1.5), PLENTY(2 / 3.0, 2 / 3.0);

		private final double ask;
		private final double bid;

		Supply(double ask, double bid) {
			this.ask = ask;
			this.bid = bid;
		}
	}

	private Haggle() {
	}

	/** What a trader wants for one of these, at least a tenth of a copper. @param skill how well the player haggles, from 0 to 1 */
	public static double ask(double worth, Stall stall, Supply supply, double skill) {
		return Math.max(0.1, worth * (stall == null ? 1 : stall.craft()) * supply.ask * (1 - HAGGLE * Math.clamp(skill, 0, 1)));
	}

	/** What a trader gives for one of these, before anyone has sold much. */
	public static double bid(double worth, Supply supply, double skill) {
		return worth * SHARE * supply.bid * (1 + HAGGLE * Math.clamp(skill, 0, 1));
	}

	/** What the player pays for so many, rounded up. */
	public static int cost(double ask, int count) {
		return (int) Math.min(Integer.MAX_VALUE, Math.ceil(ask * count - 1e-6));
	}

	/**
	 * What the player gets for all of this, rounded down. The more a player has sold on one day, the less a town gives for
	 * more, and it makes no difference whether it is sold at once or bit by bit.
	 *
	 * @param value what it would fetch if nothing had been sold yet
	 * @param sold  copper that the player has already got there today
	 */
	public static int pay(double value, double sold, boolean hall) {
		return (int) (paid(value, sold, hall ? HALL_PURSE : SMALL_PURSE) + 1e-6);
	}

	/** Each copper is worth 1 / (1 + sold / purse) of a copper once so much was sold. This adds them up. */
	private static double paid(double value, double sold, double purse) {
		double before = sold + sold * sold / (2 * purse);
		return purse * (Math.sqrt(1 + 2 * (before + value) / purse) - 1) - sold;
	}
}
