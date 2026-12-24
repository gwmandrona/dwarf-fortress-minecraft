package io.github.gwmandrona.dfworlds.fortress;

import io.github.gwmandrona.dfworlds.story.Settlement;

/** Who comes to a fortress, and who attacks it. */
public final class Growth {
	/** As many as set out together in Dwarf Fortress. */
	public static final int FIRST_WAVE = 7;
	public static final int MOST_PEOPLE = 30;
	/** Beds that it takes before anyone comes to a new place. */
	public static final int FOUNDING_BEDS = 3;
	/** After this many days without food, someone leaves. */
	public static final int HUNGER = 3;

	private Growth() {
	}

	/** Settlers who come today. Nobody moves to where there is no bed for them, or nothing to eat. */
	public static int arrivals(int people, int beds, int food, int hungryDays) {
		if (hungryDays > 0 || food < (people + 1) * Work.PORTIONS) return 0;
		return Math.min(Settlement.arrivals(people, beds), Math.max(0, MOST_PEOPLE - people));
	}

	/** Chance of an attack each season that a player is there. Small places are left alone at first. */
	public static double danger(int people) {
		return people < 5 ? 0 : Math.min(0.6, 0.15 + people * 0.015);
	}

	/** Attackers who come to a place of this size. */
	public static int besiegers(int people) {
		return Math.clamp(2 + people / 2, 3, 16);
	}

	/** Chance that a fortress holds without its founder. */
	public static double odds(int guards, int besiegers) {
		return Math.clamp(0.35 + 0.8 * guards / Math.max(1, besiegers), 0.35, 0.95);
	}
}
