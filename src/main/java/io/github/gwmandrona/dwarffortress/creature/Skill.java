package io.github.gwmandrona.dwarffortress.creature;

/** A skill that improves with use, and what it gives at Legendary. */
public enum Skill {
	SWORDSMAN("Swordsman", 0.25),
	AXEMAN("Axeman", 0.25),
	MACEMAN("Maceman", 0.25),
	SPEARMAN("Spearman", 0.25),
	ARCHER("Archer", 0.25),
	FIGHTER("Fighter", 0.10),
	SHIELD_USER("Shield user", 0.50),
	ARMOR_USER("Armor user", 0.20),
	AMBUSHER("Ambusher", 0.50);

	private final String title;
	private final double bonusAtLegendary;

	Skill(String title, double bonusAtLegendary) {
		this.title = title;
		this.bonusAtLegendary = bonusAtLegendary;
	}

	public String title() {
		return title;
	}

	/** Grows evenly from 0 when untrained to the full bonus at Legendary, then stops. */
	public double bonus(int level) {
		return bonusAtLegendary * Math.clamp(level, 0, SkillLevels.LEGENDARY) / SkillLevels.LEGENDARY;
	}
}
