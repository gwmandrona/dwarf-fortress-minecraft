package io.github.gwmandrona.dfworlds.building;

/** What goes on in a building. Homes are named for the trade of those who live there. */
public enum Kind {
	HOME, FARM, SMITHY, KITCHEN, CARPENTRY, WEAVERY, FISHERY, MASONRY, TANNERY, STUDY, MAP_ROOM, HEALER,
	SHRINE, TEMPLE, TAVERN, LIBRARY, MARKET, KEEP, GUILDHALL, MEAD_HALL, TOWER, TOMB, GATE, TRADING_HALL,
	/** Houses of guilds. The last one looks like any old storehouse. */
	ALCHEMISTS_HALL, SMITHS_HALL, HUNTERS_LODGE, THIEVES_DEN,
	/** Where a beast lives. */
	LAIR, TENT, FIRE,
	/** Older than history: a hall with a guardian, a grave under a hill, and a maze. */
	LOST_HALL, BARROW, MAZE;

	/** The kind of house for a Minecraft profession, or a plain home. */
	public static Kind ofTrade(String trade) {
		return switch (trade) {
			case "weaponsmith", "armorer", "toolsmith" -> SMITHY;
			case "fletcher" -> CARPENTRY;
			case "leatherworker" -> TANNERY;
			case "shepherd" -> WEAVERY;
			case "mason" -> MASONRY;
			case "fisherman" -> FISHERY;
			case "butcher" -> KITCHEN;
			case "farmer" -> FARM;
			case "cleric" -> HEALER;
			case "librarian" -> STUDY;
			case "cartographer" -> MAP_ROOM;
			default -> HOME;
		};
	}

	/** False for camps, lairs and the like, where nothing keeps anyone out. */
	public boolean hasWalls() { return ordinal() < LAIR.ordinal(); }

	public boolean isHome() { return ordinal() <= HEALER.ordinal(); }
}
