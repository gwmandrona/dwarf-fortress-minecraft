package io.github.gwmandrona.dfworlds.creature;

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
	AMBUSHER("Ambusher", 0.50),
	/** Only of use in worlds with lasting wounds. */
	WOUND_DRESSER("Wound dresser", 1);

	private final String title;
	private final double bonusAtLegendary;

	Skill(String title, double bonusAtLegendary) {
		this.title = title;
		this.bonusAtLegendary = bonusAtLegendary;
	}

	/** The skill that covers a Dwarf Fortress skill id such as SWORD, or null if none does. */
	public static Skill fromDwarfFortress(String id) {
		return switch (id) {
			case "SWORD", "DAGGER" -> SWORDSMAN;
			case "AXE" -> AXEMAN;
			case "MACE", "HAMMER" -> MACEMAN;
			case "SPEAR", "PIKE" -> SPEARMAN;
			case "BOW", "CROSSBOW", "BLOWGUN", "RANGED_COMBAT" -> ARCHER;
			case "MELEE_COMBAT" -> FIGHTER;
			case "SHIELD" -> SHIELD_USER;
			case "ARMOR" -> ARMOR_USER;
			case "SNEAK" -> AMBUSHER;
			case "DRESS_WOUNDS" -> WOUND_DRESSER;
			default -> null;
		};
	}

	public String title() {
		return title;
	}

	/** Grows evenly from 0 when untrained to the full bonus at Legendary, then stops. */
	public double bonus(int level) {
		return bonusAtLegendary * Math.clamp(level, 0, SkillLevels.LEGENDARY) / SkillLevels.LEGENDARY;
	}
}
