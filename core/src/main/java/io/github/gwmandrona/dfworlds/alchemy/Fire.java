package io.github.gwmandrona.dfworlds.alchemy;

/**
 * The fire under a still, and what is boiling over it. The bellows make it hotter and the damper colder, the liquid follows
 * slowly, and what it needs is to stay at the right heat for a while.
 */
public final class Fire {
	/** What the liquid does, for whoever watches it. */
	public enum Look { COLD, STILL, SIMMERS, SPITS }

	/** Ticks at the right heat until it is done. */
	public static final int WORK = 240;
	/** Ticks that a fire may take to get going, before the brew suffers. */
	private static final int PATIENCE = 240;
	public static final int BELLOWS = 12, HOTTEST = 100;
	private static final double DYING = 0.1, FOLLOWS = 0.035;
	/** Half of the range that is right, and what a legendary alchemist has on top of it. */
	private static final double WIDTH = 8, SKILLED = 6;
	/** So far above the range and for so many ticks, and it blows up. */
	private static final double TOO_HOT = 20;
	private static final int FUSE = 50;
	private static final int PURE = 25, FINE = 90, PLAIN = 220;

	private double fire, heat;
	private int work, waited, spoiled, danger;

	public Fire() {}

	public Fire(double fire, double heat, int work, int waited, int spoiled) {
		this.fire = fire;
		this.heat = heat;
		this.work = work;
		this.waited = waited;
		this.spoiled = spoiled;
	}

	/** Half the range of heat that is right. @param skill from 0 to 1, for a legendary alchemist */
	public static double width(double skill) { return WIDTH + SKILLED * skill; }

	public void blow(boolean hotter) { fire = Math.clamp(fire + (hotter ? BELLOWS : -BELLOWS), 0, HOTTEST); }

	/** One tick. @param right the heat it needs */
	public void burn(int right, double skill) {
		fire = Math.max(0, fire - DYING);
		heat += (fire - heat) * FOLLOWS;
		double width = width(skill), off = heat - right;
		if (Math.abs(off) <= width) work++;
		else if (off > 0) spoiled += 3;
		else if (work > 0 || waited++ > PATIENCE) spoiled++;
		danger = off > width + TOO_HOT ? danger + 1 : Math.max(0, danger - 1);
	}

	public Look look(int right, double skill) {
		double off = heat - right, width = width(skill);
		return heat < 8 ? Look.COLD : off < -width ? Look.STILL : off > width ? Look.SPITS : Look.SIMMERS;
	}

	public boolean isDone() { return work >= WORK; }

	public boolean bursts() { return danger >= FUSE; }

	/** True once nobody has kept it going. */
	public boolean isOut() { return fire <= 0 && heat < 5; }

	public Grade grade() { return spoiled <= PURE ? Grade.PURE : spoiled <= FINE ? Grade.FINE : spoiled <= PLAIN ? Grade.PLAIN : Grade.CRUDE; }

	public double fire() { return fire; }

	public double heat() { return heat; }

	public int work() { return work; }

	public int waited() { return waited; }

	public int spoiled() { return spoiled; }
}
