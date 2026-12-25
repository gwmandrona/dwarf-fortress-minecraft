package io.github.gwmandrona.dfworlds.ui;

import java.util.List;

/**
 * The journal's page about a player's land and throne. The server decides what is on it, so that whoever lacks the page can have the same in the chat.
 *
 * @param rows  about the player and their realm, on the left
 * @param towns about each town, on the right
 */
public record RealmView(List<Row> rows, List<Row> towns) {
	public enum Look { HEADING, PLAIN, FAINT, GOOD, BAD }

	/** A line, and what can be done about it. */
	public record Row(Look look, String text, List<Button> buttons) {
		public static Row of(Look look, String text) { return new Row(look, text, List.of()); }
	}

	/**
	 * @param action what the client sends back
	 * @param hint   what it does, or why it cannot be done
	 * @param grave  true if it takes a second click
	 */
	public record Button(String label, String action, String hint, boolean enabled, boolean grave) {
	}
}
