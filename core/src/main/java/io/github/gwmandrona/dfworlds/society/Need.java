package io.github.gwmandrona.dfworlds.society;

/** What townspeople miss when they go without it. Only they have needs. Players do not. */
public enum Need {
	COMPANY(1, "I have not had a proper talk in days."),
	DRINK(2, "I would give a lot for a drink in good company."),
	PRAYER(3, "I have not been to the altar in too long."),
	FAMILY(1, "I hardly see my family these days."),
	WORK(2, "My hands have been idle for too long.");

	/** How far down it is after going without for as long as anyone can stand. */
	public static final int UNMET = 100;
	/** From here on, people complain. */
	public static final int PRESSING = 80;
	static final int TICKS_PER_DAY = 24_000;

	private final int days;
	private final String complaint;

	Need(int days, String complaint) {
		this.days = days;
		this.complaint = complaint;
	}

	/** What someone says who has gone without. */
	public String complaint() { return complaint; }

	/** From 0 for someone who just had it to {@link #UNMET}. */
	public int after(long ticks) {
		return (int) Math.clamp(ticks * UNMET / ((long) days * TICKS_PER_DAY), 0, UNMET);
	}

	/** The ticks it takes to get to this level. */
	long ticksTo(int level) { return (long) level * days * TICKS_PER_DAY / UNMET; }
}
