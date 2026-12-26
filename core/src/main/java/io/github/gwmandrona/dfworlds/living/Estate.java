package io.github.gwmandrona.dfworlds.living;

import java.util.*;

/**
 * Everything a player with a title can see and do right now, worked out together with history so that nobody has to look at {@link Present}.
 *
 * @param towns     those they may give orders to: their own, and all of the realm if they rule it
 * @param free      towns of this people that nobody holds, which its ruler could give away. The nearest to the ruler comes first.
 * @param backing   how many towns stand behind them, their own included
 * @param needed    how many it takes to push a ruler off the throne
 * @param foes      enemies at war, if they rule
 * @param others    peoples they could go to war with, if they rule
 * @param landTax   what their own towns will pay at the end of the season
 * @param crownTax  what the rest of the realm will pay
 */
public record Estate(Reign reign, List<Town> towns, List<Integer> free, int backing, int needed, List<Foe> foes, List<Integer> others, int landTax, int crownTax) {
	/**
	 * @param own      true for their own land, and false for the rest of the realm
	 * @param problems why an order makes no sense here. Not in it if it does.
	 */
	public record Town(int site, int people, boolean own, Map<Order.Kind, String> problems) {
	}

	/**
	 * @param offers  true if they want peace
	 * @param asked   true if they were asked this season
	 * @param targets towns of theirs that an army can reach, the nearest first. Empty while there is one on the way.
	 */
	public record Foe(int civ, boolean offers, boolean asked, boolean marching, List<Integer> targets) {
	}
}
