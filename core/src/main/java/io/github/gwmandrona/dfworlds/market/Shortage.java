package io.github.gwmandrona.dfworlds.market;

/**
 * A town does not have enough of something. A town lacks one thing at a time.
 *
 * @param culprit the camp that cut the road, the town whose mine fell in, or the civilization that plundered it, by cause. Else -1.
 * @param chief   whoever leads that camp, or -1. The road is free once they are gone.
 * @param since   seasons since the export when it began
 * @param need    how much it takes to end it: hunger points of food, or metal as {@link Ware#metalIn} counts it
 * @param left    how much of that is still missing
 */
public record Shortage(int siteId, Ware ware, Cause cause, int culprit, int chief, int since, int need, int left) {
	/** Logs that prop up a mine again. */
	public static final int TIMBER = 48;

	public Shortage after(int amount) { return new Shortage(siteId, ware, cause, culprit, chief, since, need, Math.max(0, left - amount)); }

	/** True if the mine that fell in is the town's own. */
	public boolean isOwnMine() { return cause == Cause.MINE && culprit == siteId; }

	/** True if there are bandits to drive off. */
	public boolean hasCamp() { return cause == Cause.ROAD && culprit >= 0 && chief >= 0; }
}
