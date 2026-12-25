package io.github.gwmandrona.dfworlds.creature;

/**
 * How hard one stretch of land has been hunted. It recovers with time.
 *
 * @param pressure  grows with each wild animal that players kill
 * @param updatedAt the game time of that
 */
public record Quarry(double pressure, long updatedAt) {
	public static final Quarry UNTOUCHED = new Quarry(0, 0);
	static final double KILL = 6, MOST = 120;
	/** From here on, animals are rare and wary. */
	public static final double SCARCE = 40;
	/** From here on there is next to nothing left, and what lives on animals is hungry. */
	public static final double GONE = 80;
	/** Land where a great beast hunts has little left for others. */
	public static final double BEAST = 60;
	/** One Minecraft day (24,000 ticks) heals this much. */
	static final double PER_DAY = 10;

	public double at(long gameTime) {
		return Math.max(0, pressure - Math.max(0, gameTime - updatedAt) * PER_DAY / 24_000);
	}

	public Quarry afterKill(long gameTime) { return new Quarry(Math.min(MOST, at(gameTime) + KILL), gameTime); }

	/** The chance that no new animals come where some would. */
	public static double emptiness(double pressure) { return Math.min(0.97, pressure / GONE); }

	/** Minecraft days until animals are no longer scarce. */
	public static int daysToRecover(double pressure) { return (int) Math.ceil(Math.max(0, pressure - SCARCE) / PER_DAY); }
}
