package io.github.gwmandrona.dfworlds.season;

/** A quarter of a year of history. */
public enum Season {
	SPRING, SUMMER, AUTUMN, WINTER;

	private static final Season[] ALL = values();

	/** @param season any count of seasons that began with a spring */
	public static Season of(int season) { return ALL[Math.floorMod(season, 4)]; }

	/** Such as "Spring". */
	public String title() { return name().charAt(0) + name().substring(1).toLowerCase(java.util.Locale.ROOT); }

	/** Such as "spring". */
	public String word() { return name().toLowerCase(java.util.Locale.ROOT); }
}
