package io.github.gwmandrona.dfworlds.job;

/** The kinds of work there are in all jobs together. Saved by name, so never rename one. */
public enum Kind {
	/** Bring things, all at once or bit by bit. Where they come from is the player's business. */
	BRING,
	/** Find different kinds of ore near the town, and keep what comes out. */
	PROSPECT,
	/** Bring living animals. */
	HERD,
	/** Kill so many of something near the town. */
	HUNT,
	/** Follow the trail of one animal that is not like the others. */
	TRACK,
	/** Make something for someone in town. The better it is, the better the pay. */
	CRAFT,
	/** Walk through the town and see to whatever is wrong. */
	PATROL,
	/** Find an outlaw, dead or alive. */
	WANTED,
	/** Carry something to someone, whose reaction is part of the pay. */
	DELIVER,
	/** Wait on the guests of a tavern, who do not say plainly what they want. */
	SERVE
}
