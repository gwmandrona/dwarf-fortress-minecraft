package io.github.gwmandrona.dfworlds.loot;

/** How rare a find is. Saved by name, so never rename one. */
public enum Tier {
	/** Good work, worth picking up. */
	FINE("Fine find"),
	/** Something to be glad about. */
	RARE("Rare find"),
	/** A thing with a name and a past. */
	STORIED("Storied find"),
	/** There is only one. */
	UNIQUE("One of a kind");

	private final String title;

	Tier(String title) {
		this.title = title;
	}

	public String title() {
		return title;
	}

	/** True for what a player should notice from afar, and what counts as the find of the hour. */
	public boolean isExciting() {
		return this != FINE;
	}
}
