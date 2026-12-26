package io.github.gwmandrona.dfworlds.season;

import java.util.Optional;

/** Something that people do at a festival. */
public enum Act {
	RACE("a foot race"), THROWING("a throwing contest"), WRESTLING("wrestling"), DANCE("dancing"), MUSIC("music"), POETRY("poetry"), STORIES("stories"),
	PROCESSION("a procession"), CEREMONY("a ceremony");

	private final String words;

	Act(String words) { this.words = words; }

	/** In the middle of a sentence, such as "a foot race". */
	public String words() { return words; }

	/** @param type as the export names it, such as "foot_race" */
	public static Optional<Act> of(String type) {
		return Optional.ofNullable(switch (type.trim().toLowerCase(java.util.Locale.ROOT).replace(' ', '_')) {
			case "foot_race" -> RACE;
			case "throwing_competition" -> THROWING;
			case "wrestling_competition" -> WRESTLING;
			case "dance_performance", "dance_competition" -> DANCE;
			case "musical_performance", "musical_competition" -> MUSIC;
			case "poetry_recital", "poetry_competition" -> POETRY;
			case "storytelling" -> STORIES;
			case "procession" -> PROCESSION;
			case "ceremony" -> CEREMONY;
			default -> null;
		});
	}
}
