package io.github.gwmandrona.dfworlds.fighting;

/** What a master wants to see before a lesson. Saved by name, so never rename one. */
public enum Demand {
	/** Win against the master. */
	DUEL(1),
	/** Bring down enemies with the weapon of the style. */
	HUNT(10),
	/** Go where the founder fought. */
	JOURNEY(1),
	/** Win against the master of a rival style. */
	RIVAL(1),
	/** Bring down enemies who know moves themselves. */
	CHAMPIONS(3);

	private final int count;

	Demand(int count) {
		this.count = count;
	}

	/** How often it has to be done. */
	public int count() {
		return count;
	}
}
