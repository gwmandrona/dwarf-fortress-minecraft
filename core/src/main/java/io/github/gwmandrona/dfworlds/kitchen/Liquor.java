package io.github.gwmandrona.dfworlds.kitchen;

import java.util.Arrays;

/** What a cask can make, and of what. The names are those of Dwarf Fortress where it has one. Saved by name. */
public enum Liquor {
	DWARVEN_WINE("Dwarven Wine", "DWARF", "dfworlds:plump_helmet", 2, Boon.DELVE, 0x7A2A5A),
	DWARVEN_ALE("Dwarven Ale", "DWARF", "dfworlds:pig_tail", 1, Boon.WALL, 0xB87830),
	DWARVEN_BEER("Dwarven Beer", "DWARF", "dfworlds:cave_wheat", 1, Boon.HEARTH, 0xD8A848),
	DWARVEN_RUM("Dwarven Rum", "DWARF", "dfworlds:sweet_pod", 3, Boon.WAVES, 0x8A3A1C),
	STRAWBERRY_WINE("Strawberry Wine", "ELF", "sweet_berries", 2, Boon.ROAD, 0xD84060),
	GLOWBERRY_WINE("Glowberry Wine", "ELF", "glow_berries", 2, Boon.WATCH, 0xF0A030),
	SUNSHINE("Sunshine", "ELF", "sunflower", 3, Boon.CHASE, 0xFFD840),
	LONGLAND_BEER("Longland Beer", "HUMAN", "wheat", 1, Boon.HEARTH, 0xE0B850),
	MEAD("Mead", "HUMAN", "honey_bottle", 2, Boon.CRAFT, 0xE89828),
	CIDER("Cider", "HUMAN", "apple", 1, Boon.ROAD, 0xE8C060),
	RIVER_SPIRITS("River Spirits", "HUMAN", "sugar_cane", 2, Boon.WAVES, 0xB8D8C8),
	SWAMP_WHISKEY("Swamp Whiskey", "GOBLIN", "potato", 3, Boon.WATCH, 0x6A6A30);

	private final String title;
	private final String people;
	private final String base;
	private final int strength;
	private final Boon boon;
	private final int color;

	Liquor(String title, String people, String base, int strength, Boon boon, int color) {
		this.title = title;
		this.people = people;
		this.base = base;
		this.strength = strength;
		this.boon = boon;
		this.color = color;
	}

	public String title() { return title; }
	public String people() { return people; }
	/** The item that it is made of. */
	public String base() { return base; }
	/** How far it goes to the head, like the drinks of taverns. */
	public int strength() { return strength; }
	public Boon boon() { return boon; }
	public int color() { return color; }

	/** Null if nothing worth drinking comes of it. */
	public static Liquor from(String item) { return Arrays.stream(values()).filter(l -> l.base.equals(item)).findFirst().orElse(null); }
}
