package io.github.gwmandrona.dfworlds.story;

/** How a reclaimed ruin grows: beds invite settlers, and enough people make it a larger kind of place. */
public enum Settlement {
	HAMLET("hamlet", 6),
	VILLAGE("village", 12),
	TOWN("town", 24);

	/** Settlers who can arrive in one day. */
	private static final int ARRIVALS = 3;

	private final String title;
	private final int people;

	Settlement(String title, int people) {
		this.title = title;
		this.people = people;
	}

	public String title() { return title; }

	/** People it takes to be called this. */
	public int people() { return people; }

	/** The largest kind that this many people make. A place that shrinks is still a hamlet. */
	public static Settlement of(int people) {
		return people >= TOWN.people ? TOWN : people >= VILLAGE.people ? VILLAGE : HAMLET;
	}

	/** Settlers who come today. Nobody moves to a place without a free bed. */
	public static int arrivals(int people, int beds) {
		return Math.clamp(beds - people, 0, ARRIVALS);
	}
}
