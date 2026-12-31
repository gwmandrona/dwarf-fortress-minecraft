package io.github.gwmandrona.dfworlds.fighting;

/** What an enemy shows before a move, so that whoever watches can do something about it. */
public enum Sign {
	/** Comes down on whoever stands before them. A shield is no help. */
	HEAVY("Heavy blow", "Step aside. A shield does not hold it.", 0xE8492C),
	/** Reaches all around or before them. */
	WIDE("Wide swing", "Step back, or block.", 0xF0B428),
	/** Goes straight ahead, fast. */
	RUSH("Rush", "Step aside, or block.", 0x4FB4F0),
	/** Comes from afar. */
	AIM("Aimed shot", "Get behind something, block, or keep moving.", 0xB06CF0),
	/** They wait for a blow to answer it. */
	GUARD("Waiting", "Do not strike. Let them wait.", 0x62D070);

	private final String title;
	private final String advice;
	private final int color;

	Sign(String title, String advice, int color) {
		this.title = title;
		this.advice = advice;
		this.color = color;
	}

	public String title() {
		return title;
	}

	public String advice() {
		return advice;
	}

	public int color() {
		return color;
	}

	/** Whether a raised shield is an answer to it. */
	public boolean canBeBlocked() {
		return this != HEAVY && this != GUARD;
	}
}
