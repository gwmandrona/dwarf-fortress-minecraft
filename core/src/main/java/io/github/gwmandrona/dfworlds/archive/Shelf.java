package io.github.gwmandrona.dfworlds.archive;

/** Where the legends keep what. The library has a tab for each. */
public enum Shelf {
	PEOPLE("People", "player_head"),
	BEASTS("Beasts", "dragon_head"),
	GODS("Gods", "nether_star"),
	PLACES("Places", "bell"),
	GROUPS("Peoples and groups", "white_banner"),
	WARS("Wars and battles", "iron_sword"),
	ARTIFACTS("Artifacts", "golden_helmet"),
	WRITINGS("Writings", "written_book"),
	AGES("Ages of the world", "clock");

	private final String title;
	private final String icon;

	Shelf(String title, String icon) {
		this.title = title;
		this.icon = icon;
	}

	public String title() { return title; }
	/** A Minecraft item id without its namespace. */
	public String icon() { return icon; }
}
