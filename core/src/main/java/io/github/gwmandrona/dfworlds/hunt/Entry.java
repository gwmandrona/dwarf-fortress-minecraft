package io.github.gwmandrona.dfworlds.hunt;

import java.util.List;

/**
 * One kind of beast on the journal's page.
 *
 * @param body    what to draw: an id of Minecraft's, "breed" or "form" and what makes it, or an empty text
 * @param known   how many of its facts the player knows, out of {@code all}
 * @param notes   those of its kind that have a name, and what they did
 * @param figure  who it is in history, or -1
 * @param tracked true if the player follows its tracks
 */
public record Entry(String id, String title, String clan, String body, int known, int all, int kills, List<Pages.Line> lines, List<String> notes, int figure, boolean tracked) {
	/** Whoever knows its habits can find its tracks. */
	public boolean canTrack() { return lines.stream().anyMatch(line -> line.known() && line.title().equals(Fact.HABITS.title())); }
}
