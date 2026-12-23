package io.github.gwmandrona.dfworlds.lore;

/** The forms of writing in Dwarf Fortress, by what a reader finds in them. */
enum Forms {
	/** The life of one or more people. */
	LIFE,
	/** What happened, year by year. */
	CHRONICLE,
	/** Verse. */
	VERSE,
	/** What happened, told as a story. */
	TALE,
	/** Where things are. */
	ATLAS,
	/** Works of learning. */
	STUDY;

	static Forms of(String type) {
		if (has(type, "biograph", "genealog")) return LIFE;
		if (has(type, "chronicle", "history")) return CHRONICLE;
		if (has(type, "poem", "musical", "choreograph")) return VERSE;
		if (has(type, "story", "novel", "play", "letter")) return TALE;
		if (has(type, "atlas")) return ATLAS;
		return STUDY;
	}

	private static boolean has(String type, String... words) {
		for (String word : words) if (type.contains(word)) return true;
		return false;
	}
}
