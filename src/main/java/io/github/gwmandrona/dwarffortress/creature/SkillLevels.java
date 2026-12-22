package io.github.gwmandrona.dwarffortress.creature;

/** Dwarf Fortress skill levels: 500 experience for the first, then 100 more for each one after. */
public final class SkillLevels {
	public static final int LEGENDARY = 15;
	public static final int MAX = 20;

	private static final String[] NAMES = {
		"Dabbling", "Novice", "Adequate", "Competent", "Skilled", "Proficient", "Talented", "Adept",
		"Expert", "Professional", "Accomplished", "Great", "Master", "High Master", "Grand Master", "Legendary"
	};

	private SkillLevels() {
	}

	/** Total experience needed to reach a level. */
	public static int experienceFor(int level) {
		if (level < 0 || level > MAX) {
			throw new IllegalArgumentException("Skill level out of range: " + level);
		}
		return level * (450 + 50 * level);
	}

	public static int levelAt(int experience) {
		int level = 0;
		while (level < MAX && experience >= experienceFor(level + 1)) {
			level++;
		}
		return level;
	}

	public static String nameOf(int level) {
		if (level > LEGENDARY) {
			return "Legendary+" + (level - LEGENDARY);
		}
		return NAMES[Math.max(0, level)];
	}
}
