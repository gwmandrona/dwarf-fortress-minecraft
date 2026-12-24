package io.github.gwmandrona.dfworlds.ui;

import java.util.List;

/**
 * What the journal shows about a player's fortress.
 *
 * @param name     empty if the player has none
 * @param standing what kind of place it is, and who founded it
 * @param near     false if the player is too far away to know more than its people
 * @param commands true if the player may give out work
 * @param foodDays how long the food lasts
 * @param stores   what lies there, the most first
 * @param rooms    what was recognized, such as "Kitchen" or "2 Bedrooms"
 * @param advice   what it needs next
 * @param orders   what the settlers are to dig and build, the most urgent first
 * @param deals    what is agreed with traders
 * @param mostDeals how many deals there can be
 */
public record FortressView(String name, String standing, boolean near, boolean commands, int people, int beds, int guards, int foodDays,
		List<String> stores, List<String> rooms, String advice, List<Settler> settlers, List<Order> orders, List<Order> deals, int mostDeals) {
	public static final FortressView NONE = new FortressView("", "", false, false, 0, 0, 0, 0, List.of(), List.of(), "", List.of(), List.of(), List.of(), 0);

	/**
	 * @param job   the ordinal of a {@link io.github.gwmandrona.dfworlds.fortress.Job}, or -1 for a child
	 * @param skill how good they are at it, or an empty string
	 * @param office such as "Baron", for someone who does not work, or an empty string
	 * @param note  what they got done last, or what keeps them from it
	 * @param stuck true if the note tells of a problem
	 */
	public record Settler(int figureId, String name, int job, String office, String skill, String mood, String note, boolean stuck) {
	}

	/**
	 * An order to the settlers, or a deal with traders.
	 *
	 * @param title what it is, and how large
	 * @param note  how much is left, or what it is waiting for
	 * @param stuck true if the note tells of a problem
	 */
	public record Order(int id, String title, String note, boolean stuck) {
	}

	public FortressView {
		stores = List.copyOf(stores);
		rooms = List.copyOf(rooms);
		settlers = List.copyOf(settlers);
		orders = List.copyOf(orders);
		deals = List.copyOf(deals);
	}

	public boolean exists() {
		return !name.isEmpty();
	}
}
