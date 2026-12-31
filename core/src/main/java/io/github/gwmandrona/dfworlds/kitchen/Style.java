package io.github.gwmandrona.dfworlds.kitchen;

import java.util.List;

/** How something is made, which decides how long it keeps. Saved by name. */
public enum Style {
	STEW("Stew", 2, true),
	SOUP("Soup", 2, true),
	ROAST("Roast", 3, true),
	PIE("Pie", 5, true),
	DUMPLINGS("Dumplings", 3, true),
	SALAD("Salad", 2, false),
	COMPOTE("Compote", 6, false),
	CAKE("Cake", 6, false),
	BISCUITS("Biscuits", 20, false);

	private final String title;
	private final int days;
	private final boolean hot;

	Style(String title, int days, boolean hot) {
		this.title = title;
		this.days = days;
		this.hot = hot;
	}

	public String title() { return title; }
	/** Days until it is no longer fresh. */
	public int days() { return days; }
	/** True for what is best straight from the fire. */
	public boolean isHot() { return hot; }

	/** What comes out if somebody just throws these together. */
	static Style of(List<Ingredient> parts) {
		boolean grain = has(parts, Fare.GRAIN), flesh = has(parts, Fare.MEAT) || has(parts, Fare.FISH), garden = has(parts, Fare.ROOT) || has(parts, Fare.MUSHROOM), fruit = has(parts, Fare.FRUIT);
		if (grain) return flesh || garden || fruit ? PIE : has(parts, Fare.SWEET) && has(parts, Fare.DAIRY) ? CAKE : BISCUITS;
		if (flesh) return garden ? STEW : ROAST;
		return garden ? SOUP : COMPOTE;
	}

	private static boolean has(List<Ingredient> parts, Fare fare) { return parts.stream().anyMatch(p -> p.fare() == fare); }
}
