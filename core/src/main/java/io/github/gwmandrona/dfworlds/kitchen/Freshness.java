package io.github.gwmandrona.dfworlds.kitchen;

/** Never less than what any other food does: old food still fills you, only the boost gets shorter. */
public enum Freshness {
	HOT("Hot from the pot", 1.25),
	FRESH("Fresh", 1),
	OLD("Not fresh any more", 0.6);

	/** Meals are dated by the quarter of the day, so that what was cooked together stacks. */
	public static final int QUARTER = 6000;
	private static final int PER_DAY = 4;

	private final String title;
	private final double time;

	Freshness(String title, double time) {
		this.title = title;
		this.time = time;
	}

	public String title() { return title; }
	/** How much longer or shorter a boost lasts. */
	public double time() { return time; }

	/** @param cooked and now in quarters of a day. A clock that was turned back spoils nothing. */
	public static Freshness of(Style style, long cooked, long now) {
		long age = Math.max(0, now - cooked);
		return style.isHot() && age <= 1 ? HOT : age <= (long) style.days() * PER_DAY ? FRESH : OLD;
	}
}
