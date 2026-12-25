package io.github.gwmandrona.dfworlds.season;

/** A point in the year. @param progress how much of the season is over, from 0 to 1 */
public record Moment(int year, Season season, double progress) {
	/** Seasons change their looks once in the middle. 0 or 1. */
	public int half() { return progress < 0.5 ? 0 : 1; }
}
