package io.github.gwmandrona.dfworlds.dungeon;

/** What a dungeon was made for. It decides which rooms there are and in which order. */
public enum Make {
	/** People of rank lie here, each in their own crypt, and the greatest of them at the end. */
	TOMB("tomb"),
	/** A demon keeps the slab with its true name here. */
	VAULT("vault"),
	/** Winding ways that somebody was shut into. */
	MAZE("labyrinth"),
	/** Older than history, and watched ever since. */
	LOST("ruin older than history"),
	/** Nobody built it. A beast lives in it. */
	DEN("den");

	private final String word;

	Make(String word) { this.word = word; }

	public String word() { return word; }

	/** True if people cut it from the rock, so that there are walls, traps and riddles. */
	public boolean isBuilt() { return this != DEN; }
}
