package io.github.gwmandrona.dwarffortress.creature;

/** How angry the wildlife of one savage region is. It fades with time. */
public final class Agitation {
	public static final double THRESHOLD = 100;
	static final double MAX = 200;
	/** One Minecraft day (24,000 ticks) calms a region by this much. */
	static final double CALM_PER_DAY = 50;

	private double level;
	private long updatedAt;

	public Agitation(double level, long updatedAt) {
		this.level = Math.clamp(level, 0, MAX);
		this.updatedAt = updatedAt;
	}

	/** @param amount for example 1 for a felled log or 2 for a caught fish */
	public void disturb(double amount, long gameTime) {
		level = Math.min(MAX, levelAt(gameTime) + Math.max(0, amount));
		updatedAt = Math.max(updatedAt, gameTime);
	}

	public double levelAt(long gameTime) {
		long elapsed = Math.max(0, gameTime - updatedAt);
		return Math.max(0, level - elapsed * CALM_PER_DAY / 24_000);
	}

	public boolean isAgitated(long gameTime) {
		return levelAt(gameTime) >= THRESHOLD;
	}
}
