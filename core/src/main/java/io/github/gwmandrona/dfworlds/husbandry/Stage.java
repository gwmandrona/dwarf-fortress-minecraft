package io.github.gwmandrona.dfworlds.husbandry;

/** How well an animal is trained. Saved by name, so never rename one. */
public enum Stage {
	/** Leaves people alone, but does not obey yet. */
	SEMI_WILD("Semi-wild", 1),
	/** Comes along, stays when told to, carries a rider and can learn to fight. */
	TRAINED("Trained", 2),
	WELL_TRAINED("Well trained", 4),
	EXPERTLY_TRAINED("Expertly trained", 7),
	MASTERFULLY_TRAINED("Masterfully trained", 12),
	/** Only for those who learned it young. */
	TAME("Tame", 0);

	private static final int DAY = 24_000;

	private final String title;
	private final int days;

	Stage(String title, int days) {
		this.title = title;
		this.days = days;
	}

	public String title() {
		return title;
	}

	/** Minecraft days without a lesson until it forgets one stage, or 0 if it never does. */
	public int days() {
		return days;
	}

	int ticks() {
		return days * DAY;
	}

	public boolean obeys() {
		return this != SEMI_WILD;
	}

	/** The best that an animal can reach that was caught as an adult. */
	public boolean isBest() {
		return compareTo(MASTERFULLY_TRAINED) >= 0;
	}

	Stage better() {
		return isBest() ? this : values()[ordinal() + 1];
	}
}
