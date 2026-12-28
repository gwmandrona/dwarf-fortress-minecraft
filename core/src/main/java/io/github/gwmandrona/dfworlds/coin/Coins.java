package io.github.gwmandrona.dfworlds.coin;

import java.util.ArrayList;
import java.util.List;

/** Amounts of money. All of them are counted in copper coins, the smallest there is. */
public final class Coins {
	/** What each coin is worth, from the smallest. */
	public enum Coin {
		COPPER("dfworlds:copper_coin", 1), SILVER("dfworlds:silver_coin", 10), GOLD("dfworlds:gold_coin", 100);

		private final String item;
		private final int worth;

		Coin(String item, int worth) {
			this.item = item;
			this.worth = worth;
		}

		public String item() {
			return item;
		}

		public int worth() {
			return worth;
		}
	}

	/** As many coins as fit in one slot. */
	public static final int STACK = 64;

	/** So many of one kind of coin. */
	public record Pile(Coin coin, int count) {
		public int worth() {
			return coin.worth * count;
		}
	}

	private Coins() {
	}

	public static int silver(int count) {
		return count * Coin.SILVER.worth;
	}

	/** Such as "2 gold and 5 silver". */
	public static String words(int copper) {
		List<String> parts = new ArrayList<>();
		for (Pile pile : count(copper)) {
			parts.add(pile.count + " " + pile.coin.name().toLowerCase(java.util.Locale.ROOT));
		}
		if (parts.isEmpty()) {
			return "nothing";
		}
		String last = parts.removeLast();
		return parts.isEmpty() ? last : String.join(", ", parts) + " and " + last;
	}

	/** The same for an amount in silver, as most prices are. */
	public static String silverWords(int silver) {
		return words(silver(silver));
	}

	/** The fewest coins that make up an amount, the largest first. */
	public static List<Pile> count(int copper) {
		List<Pile> piles = new ArrayList<>();
		int left = Math.max(0, copper);
		for (Coin coin : List.of(Coin.GOLD, Coin.SILVER, Coin.COPPER)) {
			if (left >= coin.worth) {
				piles.add(new Pile(coin, left / coin.worth));
				left %= coin.worth;
			}
		}
		return piles;
	}

	/**
	 * A price in coins of one kind, because a trader's list has room for no more. It is exact as long as it can be, and
	 * rounded up otherwise.
	 */
	public static Pile price(int copper) {
		int least = Math.max(1, copper);
		for (Coin coin : List.of(Coin.GOLD, Coin.SILVER, Coin.COPPER)) {
			if (least % coin.worth == 0 && least / coin.worth <= STACK) {
				return new Pile(coin, least / coin.worth);
			}
		}
		Coin coin = least <= STACK * Coin.SILVER.worth ? Coin.SILVER : Coin.GOLD;
		return new Pile(coin, Math.min(STACK, Math.ceilDiv(least, coin.worth)));
	}

	/** Adds without ever running over. */
	public static int add(int copper, int more) {
		return (int) Math.clamp((long) copper + more, 0, Integer.MAX_VALUE);
	}
}
