package io.github.gwmandrona.dfworlds.job;

/** How far someone has come in a job. It belongs to them and not to the town, so it stays when they leave. */
public enum Rank {
	APPRENTICE("Apprentice", 0, 1, 2, ""),
	JOURNEYMAN("Journeyman", 5, 1.25, 3, "You have more tasks to choose from, and better pay."),
	EXPERT("Expert", 15, 1.5, 3, "You get a special order every day, and the traders of the towns you work for ask a tenth less."),
	MASTER("Master", 35, 1.75, 3, "You can have a third job, and nobody is paid better.");

	/** Jobs at the same time, for most and for those who are a master of one. */
	private static final int JOBS = 2, JOBS_FOR_MASTERS = 3;

	private final String title;
	private final int from;
	private final double pay;
	private final int choices;
	private final String gain;

	Rank(String title, int from, double pay, int choices, String gain) {
		this.title = title;
		this.from = from;
		this.pay = pay;
		this.choices = choices;
		this.gain = gain;
	}

	public String title() {
		return title;
	}

	/** Good work it takes. An ordinary task counts as one, and a special order as two. */
	public int from() {
		return from;
	}

	/** What labor is paid, as a factor. */
	public double pay() {
		return pay;
	}

	/** Tasks to choose from each day. */
	public int choices() {
		return choices;
	}

	/** What comes with it, in a sentence. */
	public String gain() {
		return gain;
	}

	public static Rank of(int points) {
		Rank rank = APPRENTICE;
		for (Rank next : values()) {
			if (points >= next.from) {
				rank = next;
			}
		}
		return rank;
	}

	/** Null for a master. */
	public Rank next() {
		return this == MASTER ? null : values()[ordinal() + 1];
	}

	/** How many jobs someone can have at once. @param best the highest rank they have in any job */
	public static int slots(Rank best) {
		return best == MASTER ? JOBS_FOR_MASTERS : JOBS;
	}
}
