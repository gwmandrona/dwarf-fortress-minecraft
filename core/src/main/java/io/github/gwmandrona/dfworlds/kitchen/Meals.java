package io.github.gwmandrona.dfworlds.kitchen;

import java.util.EnumMap;
import java.util.Map;

/**
 * What somebody has in their belly: one meal and one drink, each with what it does and the ticks it has left.
 *
 * @param meal and drink are empty once their time is over
 */
public record Meals(Course meal, Course drink) {
	/** @param title what it was, for the player */
	public record Course(String title, Map<Boon, Integer> boons, int ticks) {
		public static final Course NONE = new Course("", Map.of(), 0);

		/** How good it still is. */
		long worth() { return (long) ticks * boons.values().stream().mapToInt(Integer::intValue).sum(); }

		Course after(int passed) { return ticks <= passed ? NONE : new Course(title, boons, ticks - passed); }

		public boolean isOver() { return ticks <= 0; }
	}

	/** A boon as it is now. */
	public record Now(int level, int ticks) {}

	public static final Meals NONE = new Meals(Course.NONE, Course.NONE);

	/** Somebody eats this. What is better stays, so nobody loses anything by eating. */
	public Meals eat(Course next) { return isBetter(next, meal) ? new Meals(next, drink) : this; }

	public Meals drink(Course next) { return isBetter(next, drink) ? new Meals(meal, next) : this; }

	private static boolean isBetter(Course next, Course now) { return next.worth() >= now.worth(); }

	public Meals after(int ticks) { return new Meals(meal.after(ticks), drink.after(ticks)); }

	public boolean isEmpty() { return meal.isOver() && drink.isOver(); }

	/** Everything they have of both. A meal and a drink for the same plan add up, but never above {@link Boon#MOST}. */
	public Map<Boon, Now> boons() {
		Map<Boon, Now> all = new EnumMap<>(Boon.class);
		for (Course course : new Course[] {meal, drink}) {
			// As long as both work, the shorter one decides how long it stays like this.
			course.boons().forEach((boon, level) -> all.merge(boon, new Now(level, course.ticks()), (a, b) -> new Now(Math.min(Boon.MOST, a.level + b.level), Math.min(a.ticks, b.ticks))));
		}
		return all;
	}
}
