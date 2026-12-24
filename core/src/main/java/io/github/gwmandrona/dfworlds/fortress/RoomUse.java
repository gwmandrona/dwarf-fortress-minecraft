package io.github.gwmandrona.dfworlds.fortress;

/** What a room is good for. One room can have several uses. */
public enum RoomUse {
	HALL("Great hall", "a room with 4 stairs to sit on and 20 free blocks of floor"),
	BEDROOM("Bedroom", "a room with one bed and no work in it"),
	DORMITORY("Dormitory", "a room with more beds"),
	STORE("Storeroom", "a room with a chest or barrel, but no bed"),
	KITCHEN("Kitchen", "a room with a furnace, smoker or campfire"),
	BREWERY("Brewery", "a room with a cauldron or brewing stand"),
	SMITHY("Smithy", "a room with a blast furnace, anvil or smithing table"),
	MASONRY("Mason's workshop", "a room with a stonecutter"),
	CARPENTRY("Carpenter's workshop", "a room with a crafting table"),
	BARRACKS("Barracks", "a room with a grindstone");

	private final String title;
	private final String needs;

	RoomUse(String title, String needs) {
		this.title = title;
		this.needs = needs;
	}

	public String title() {
		return title;
	}

	/** What makes a room this, for a player who wants one. */
	public String needs() {
		return needs;
	}
}
