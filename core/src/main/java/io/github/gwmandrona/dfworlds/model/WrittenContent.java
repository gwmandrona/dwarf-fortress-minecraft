package io.github.gwmandrona.dfworlds.model;

import java.util.List;

/**
 * A book, poem or other text. The export says what it is about, but not what it says.
 *
 * @param type       such as "poem" or "short story", in lower case
 * @param authorId   a historical figure, or -1
 * @param styles     such as "melancholy", in lower case
 * @param references what it is about, as far as the export says
 */
public record WrittenContent(int id, String title, String type, int authorId, List<String> styles, List<Reference> references) {
	/** Something a text is about. Some kinds have no id, which is then -1. {@code type} is such as "SITE" or "HISTORICAL_EVENT". */
	public record Reference(String type, int id) {
	}

	public WrittenContent(int id, String title, String type, int authorId) {
		this(id, title, type, authorId, List.of(), List.of());
	}

	/** True if reading it teaches the secrets of life and death. The game links those texts to the magic they teach. */
	public boolean teachesSecret() {
		return references.stream().anyMatch(r -> r.type().equals("INTERACTION"));
	}
}
