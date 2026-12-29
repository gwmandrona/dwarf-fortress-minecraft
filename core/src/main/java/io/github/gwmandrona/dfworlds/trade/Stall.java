package io.github.gwmandrona.dfworlds.trade;

import java.util.List;

/** The stalls of a trading hall, in the order in which a visitor passes them. Saved by name, so never rename one. */
public enum Stall {
	FOOD("Food", "Grocer", 1), ANIMALS("Animals", "Animal dealer", 1), METALS("Metals", "Metal trader", 1), ARMS("Arms", "Arms dealer", 2.2), MATERIALS("Materials", "Merchant", 1),
	RARITIES("Rare goods", "Curio dealer", 1.2);

	/** What a trader in a place without a hall is called. */
	public static final String GENERAL = "Trader";
	public static final List<Stall> ALL = List.of(values());

	private final String title;
	private final String trader;
	private final double craft;

	Stall(String title, String trader, double craft) {
		this.title = title;
		this.trader = trader;
		this.craft = craft;
	}

	public String title() {
		return title;
	}

	/** What the one behind the counter is called. */
	public String trader() {
		return trader;
	}

	/** How many times its worth something costs here, because somebody had to make or find it. Nobody pays a player for that. */
	double craft() {
		return craft;
	}
}
