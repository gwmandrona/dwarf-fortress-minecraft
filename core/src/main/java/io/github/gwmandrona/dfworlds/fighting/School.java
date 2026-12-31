package io.github.gwmandrona.dfworlds.fighting;

import java.util.List;

/**
 * A way to fight that somebody in this world thought up, and that others teach to this day. Players know it as a style.
 *
 * @param founder  historical figure who thought it up. Every founder has only one, so this is the style's id, too
 * @param name     such as "the Falling Anvil"
 * @param race     of the founder, such as DWARF
 * @param home     the site where it is taught
 * @param year     of its founding
 * @param tale     how it came about, as one sentence
 * @param rival    the founder of a style that its masters look down on, or -1
 * @param trial    what comes before the first lesson
 * @param proof    what comes before the last one
 * @param journey  where the founder fought, for {@link Demand#JOURNEY}
 */
public record School(int founder, String name, Weapon weapon, Move first, Stance stance, Move second, String race, int home, int year, String tale, int rival, Demand trial, Demand proof, int journey) {
	/** First move, stance, second move. */
	public static final int LESSONS = 3;

	public List<Move> moves() {
		return List.of(first, second);
	}

	/** What the player learns in a lesson, counted from 0. */
	public String subject(int lesson) {
		return switch (lesson) {
			case 0 -> first.title();
			case 1 -> stance.title();
			default -> second.title();
		};
	}

	/** What has to be done before this lesson, counted from 0, or null if practice is all it takes. */
	public Demand before(int lesson) {
		return lesson == 0 ? trial : lesson == 2 ? proof : null;
	}

	/** At the start of a sentence. */
	public String title() {
		return "The" + name.substring(3);
	}

	School with(int other, Demand last) {
		return new School(founder, name, weapon, first, stance, second, race, home, year, tale, other, trial, last, journey);
	}
}
