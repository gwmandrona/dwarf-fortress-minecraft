package io.github.gwmandrona.dfworlds.property;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Prices;
import java.util.ArrayList;
import java.util.List;

/**
 * What land and houses cost: by how large the town is and what is sold, and then more or less for every reason there is.
 *
 * @param base    in copper, before any of the reasons
 * @param reasons why it costs more or less
 */
public record Valuation(int base, List<Reason> reasons) {
	/** How a buyer stands with the people of a town. */
	public enum Buyer { STRANGER, RESPECTED, HONORED, LORD }

	/** @param percent added to the price, or taken off if it is below zero */
	public record Reason(String words, int percent) {}

	/**
	 * How a town fares.
	 *
	 * @param size     0 for a hamlet, 1 for a village and 2 for a town
	 * @param attacked true if it was attacked in the last few years
	 */
	public record Town(int size, boolean attacked, boolean grows, boolean shrinks, boolean walled, boolean isShort) {}

	/** Rings of houses around the square. Closer ones cost more, and further ones less. */
	private static final int USUAL_RING = 2;
	private static final int NEAR = 15, FAR = -10;

	/** @param floor how many blocks of floor its house has, or 0 for land */
	public static Valuation of(Holding.Kind kind, int floor, int ring, boolean empty, Town town) {
		int base = kind == Holding.Kind.ROOM ? 0 : Coins.silver(Prices.LAND[town.size]) * (kind == Holding.Kind.ESTATE ? Prices.LARGE_LAND : 1);
		base += floor * Prices.FLOOR_COPPER[town.size];
		List<Reason> reasons = new ArrayList<>();
		if (ring < USUAL_RING) reasons.add(new Reason("Close to the square", NEAR));
		if (ring > USUAL_RING) reasons.add(new Reason("At the edge of town", FAR));
		if (empty) reasons.add(new Reason("Stands empty", -35));
		if (town.attacked) reasons.add(new Reason("The town was attacked", -25));
		if (town.grows) reasons.add(new Reason("People move here", 20));
		if (town.shrinks) reasons.add(new Reason("People are leaving", -20));
		if (town.walled) reasons.add(new Reason("Behind a town wall", 10));
		if (town.isShort) reasons.add(new Reason("The town lacks what it needs", -10));
		return new Valuation(base, List.copyOf(reasons));
	}

	/** The same for somebody who wants to buy. */
	public Valuation to(Buyer buyer) {
		Reason reason = switch (buyer) {
			case STRANGER -> new Reason("You are a stranger here", 15);
			case RESPECTED -> null;
			case HONORED -> new Reason("You are honored here", -10);
			case LORD -> new Reason("The land is under you", -50);
		};
		if (reason == null) return this;
		List<Reason> all = new ArrayList<>(reasons);
		all.add(reason);
		return new Valuation(base, List.copyOf(all));
	}

	/** In copper, but always whole silver. */
	public int price() {
		double price = base;
		for (Reason reason : reasons) price *= 1 + reason.percent / 100.0;
		return Coins.silver((int) Math.max(1, Math.round(price / Coins.silver(1))));
	}

	/** What a town gives to have it back. Never more than was paid for it, or there would be money in moving house. */
	public int refund(int paid) { return Math.min(paid, Coins.silver((int) (price() * Prices.RESALE / Coins.silver(1)))); }

	/** What new rulers ask to respect what others signed. */
	public int ransom() { return Coins.silver((int) Math.max(1, Math.round(price() * Prices.RANSOM / Coins.silver(1)))); }

	/** What townspeople ask to build a house with so much floor. They do not ask for the ground. */
	public static int building(int floor, int size) { return Coins.silver(Math.max(1, floor * Prices.FLOOR_COPPER[size] / Coins.silver(1))); }
}
