package io.github.gwmandrona.dfworlds.smithing;

import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import java.util.random.RandomGenerator;

/** How well a thing was made, with Dwarf Fortress's own steps and marks. Saved by name, so never rename one. */
public enum Quality {
	ORDINARY("", ""),
	WELL_CRAFTED("Well-crafted", "-"),
	FINELY_CRAFTED("Finely-crafted", "+"),
	SUPERIOR("Superior quality", "*"),
	EXCEPTIONAL("Exceptional", "≡"),
	MASTERWORK("Masterwork", "☼");

	/** Chance to get one step further, for someone who never held a hammer and for a legendary smith. The latter makes a masterwork 27% of the time. */
	private static final double UNSKILLED = 0.15, LEGENDARY = 0.77;
	private static final double DURABILITY_STEP = 0.2;
	private static final double DAMAGE_STEP = 0.5;
	private static final double DIGGING_STEP = 1;
	private static final double TOUGHNESS_STEP = 0.2;

	private final String title;
	private final String mark;

	Quality(String title, String mark) {
		this.title = title;
		this.mark = mark;
	}

	/** Such as "Finely-crafted", or an empty string for ordinary work. */
	public String title() {
		return title;
	}

	/** Goes on both sides of a thing's name. */
	public String mark() {
		return mark;
	}

	/** What someone makes who has this level of the metalsmith's skill. */
	public static Quality roll(int level, RandomGenerator random) {
		double chance = UNSKILLED + (LEGENDARY - UNSKILLED) * Math.clamp(level, 0, SkillLevels.LEGENDARY) / SkillLevels.LEGENDARY;
		int step = 0;
		while (step < MASTERWORK.ordinal() && random.nextDouble() < chance) {
			step++;
		}
		return values()[step];
	}

	public Quality atLeast(Quality other) {
		return compareTo(other) < 0 ? other : this;
	}

	public Quality atMost(Quality other) {
		return compareTo(other) > 0 ? other : this;
	}

	/** How much a thing takes before it breaks. A masterwork lasts twice as long as ordinary work. */
	public int durability(int ordinary) {
		return (int) Math.round(ordinary * (1 + DURABILITY_STEP * ordinal()));
	}

	/** More attack damage. */
	public double damage() {
		return DAMAGE_STEP * ordinal();
	}

	/** More speed at digging, in the unit of Minecraft's mining efficiency. */
	public double digging() {
		return DIGGING_STEP * ordinal();
	}

	/** More armor toughness, for each piece. */
	public double toughness() {
		return TOUGHNESS_STEP * ordinal();
	}
}
