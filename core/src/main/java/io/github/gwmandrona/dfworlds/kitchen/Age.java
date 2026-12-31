package io.github.gwmandrona.dfworlds.kitchen;

/** How long a drink lay in its cask. Saved by name. */
public enum Age {
	YOUNG("Young", 0.5, 1, 6),
	MELLOW("Mellow", 1.5, 1, 10),
	OLD("Old", 4, 2, 12),
	VINTAGE("Vintage", 8, 2, 20);

	public static final int DAY = 24_000;

	private final String title;
	private final double days;
	private final int level;
	private final int minutes;

	Age(String title, double days, int level, int minutes) {
		this.title = title;
		this.days = days;
		this.level = level;
		this.minutes = minutes;
	}

	public String title() { return title; }
	/** Ticks in the cask until it is that old. */
	public long from() { return (long) (days * DAY); }
	/** How strong its boon is. */
	public int level() { return level; }
	public int minutes() { return minutes; }

	/** Null as long as it still ferments. */
	public static Age of(long ticks) {
		Age found = null;
		for (Age each : values()) if (ticks >= each.from()) found = each;
		return found;
	}

	/** Null for the oldest. */
	public Age next() { return this == VINTAGE ? null : values()[ordinal() + 1]; }
}
