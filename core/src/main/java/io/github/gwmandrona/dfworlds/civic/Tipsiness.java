package io.github.gwmandrona.dfworlds.civic;

/**
 * How much someone has had to drink.
 *
 * @param amount the strength of the drinks not yet slept off
 * @param since  the game time when that was so
 */
public record Tipsiness(int amount, long since) {
	public static final Tipsiness SOBER = new Tipsiness(0, 0);
	/** One point of strength wears off in this many ticks. */
	private static final int FADE = 1200;

	/** From sober to worst. */
	public enum Stage { SOBER, MERRY, DRUNK, FLOORED }

	public Tipsiness drink(int strength, long now) {
		return new Tipsiness(left(now) + strength, now);
	}

	public int left(long now) {
		return (int) Math.max(0, amount - Math.max(0, now - since) / FADE);
	}

	public Stage stage(long now) {
		int left = left(now);
		return left >= 10 ? Stage.FLOORED : left >= 6 ? Stage.DRUNK : left >= 3 ? Stage.MERRY : Stage.SOBER;
	}
}
