package io.github.gwmandrona.dfworlds.market;

/** Why a town runs short of something. */
public enum Cause {
	/** Nothing grew that year. */
	HARVEST,
	/** Traders do not get through. */
	ROAD,
	/** The mine has fallen in, there or in the town that the metal comes from. */
	MINE,
	/** Somebody burned the stores. */
	FIRE,
	/** An army took everything. */
	WAR,
	/** The snow lies high, and what was put by does not last. */
	WINTER
}
