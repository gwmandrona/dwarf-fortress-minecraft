package io.github.gwmandrona.dfworlds.kitchen;

/** Kinds of ingredients. Recipes ask for them, and people have opinions about them. Saved by name. */
public enum Fare {
	MEAT("meat", "Any meat", 0xA0603A),
	FISH("fish", "Any fish", 0xD8A088),
	GRAIN("grain", "Any grain", 0xD8B46A),
	ROOT("roots", "Any root", 0xD88A3A),
	MUSHROOM("mushrooms", "Any mushroom", 0x9A6AA8),
	FRUIT("fruit", "Any fruit", 0xC84A4A),
	SWEET("sweet things", "Anything sweet", 0xE8B04A),
	DAIRY("milk and eggs", "Milk or an egg", 0xF0E4C0),
	SPICE("strong herbs", "Any spice", 0x7A9A4A),
	DRINK("a drop of drink", "Any drink from a cask", 0x8A3A4A);

	private final String title;
	private final String any;
	private final int color;

	Fare(String title, String any, int color) {
		this.title = title;
		this.any = any;
		this.color = color;
	}

	/** As in "I like mushrooms". */
	public String title() { return title; }
	/** What a recipe says that takes any of them. */
	public String any() { return any; }
	public int color() { return color; }
}
