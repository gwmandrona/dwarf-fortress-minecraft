package io.github.gwmandrona.dfworlds.kitchen;

import java.util.Locale;

/** What a good meal or drink does for hours afterwards. All of them are gentle, and each suits a plan. Saved by name, so never rename one. */
public enum Boon {
	ROAD("Traveler's Legs", "for the road", 0.05, "You walk %d%% faster."),
	DELVE("Miner's Arms", "for the mine", 0.10, "You dig and chop %d%% faster."),
	CHASE("Hunter's Calm", "for the hunt", 0.08, "You do %d%% more damage to beasts and wild animals."),
	WALL("Full Heart", "for a fight", 2, "%d more health."),
	WAVES("Sea Legs", "for the sea", 0.12, "You swim faster, your breath lasts %d times as long, and fish bite better."),
	WATCH("Night Watch", "for the dark", 0.06, "In the dark, everything hurts you %d%% less."),
	CRAFT("Clear Head", "for learning", 0.10, "You learn every skill %d%% faster."),
	HEARTH("Warm Belly", "for getting well", 0, "You heal half a heart every %d seconds once nothing has hurt you for ten.");

	/** Nothing from the kitchen gets stronger than this, however much is on the table. */
	public static final int MOST = 3;

	private final String title;
	private final String plan;
	private final double step;
	private final String effect;

	Boon(String title, String plan, double step, String effect) {
		this.title = title;
		this.plan = plan;
		this.step = step;
		this.effect = effect;
	}

	public String id() { return name().toLowerCase(Locale.ROOT); }
	public String title() { return title; }
	/** Such as "for the road". */
	public String plan() { return plan; }
	/** What each level adds: a share, or points of health. */
	public double step() { return step; }
	/** Seconds from one half heart to the next, for {@link #HEARTH}. */
	public static int pause(int level) { return Math.max(4, 12 - 3 * level); }

	public String effect(int level) {
		return effect.formatted(this == HEARTH ? pause(level) : this == WAVES ? level + 1 : this == WALL ? Math.round(step * level) : Math.round(step * level * 100));
	}

	/** With its level, such as "Miner's Arms II". */
	public String title(int level) { return title + (level > 1 ? " " + "I".repeat(level) : ""); }
}
