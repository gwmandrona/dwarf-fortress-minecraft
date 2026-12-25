package io.github.gwmandrona.dfworlds.lore;

import java.util.ArrayList;
import java.util.List;

/** Breaks text into pages that fit Minecraft's book, measured with the widths of its font. */
public final class Pages {
	private static final int LINES = 14;
	private static final int WIDTH = 114;
	/** How many lines of a paragraph have to stay together. */
	private static final int TOGETHER = 2;
	/** A book by one of the people. The game itself has no limit for written books. */
	public static final int MOST = 100;

	private final List<String> pages = new ArrayList<>();
	private final StringBuilder page = new StringBuilder();
	private int lines;

	/** Adds text with an empty line before it. A paragraph that does not fit starts a new page, unless it is longer than one. */
	public Pages paragraph(String text) { return add(text, 1); }

	/** The same without the empty line, for the next point of a list. */
	public Pages point(String text) { return add(text, 0); }

	/** Like {@link #paragraph}, but it may go on overleaf, which wastes less paper. A few lines of it stay together. */
	public Pages flow(String text) { return add(text, 1, Math.min(TOGETHER, lines(text))); }

	private Pages add(String text, int gap) { return add(text, gap, lines(text)); }

	/** @param needed how many lines have to fit on this page for it to begin here */
	private Pages add(String text, int gap, int needed) {
		if (lines > 0 && lines + gap + needed > LINES) turn();
		if (lines > 0 && gap > 0) {
			page.append('\n');
			lines++;
		}
		for (String line : text.split("\n")) {
			for (String word : line.split(" ")) {
				String grown = lastLine() + (lastLine().isEmpty() ? "" : " ") + word;
				if (!lastLine().isEmpty() && width(grown) > WIDTH) {
					// The game wraps by itself, so the space stays and only the count goes up.
					lines++;
					if (lines >= LINES) turn();
					wrapped.setLength(0);
				}
				if (!wrapped.isEmpty() || !page.isEmpty() && page.charAt(page.length() - 1) != '\n') page.append(' ');
				if (!wrapped.isEmpty()) wrapped.append(' ');
				wrapped.append(word);
				page.append(word);
			}
			page.append('\n');
			wrapped.setLength(0);
			lines++;
			if (lines >= LINES) turn();
		}
		return this;
	}

	/** The line being written, as the game will show it. */
	private final StringBuilder wrapped = new StringBuilder();

	private String lastLine() { return wrapped.toString(); }

	/** True if this title and the first lines of what {@link #flow flows} after it still fit on this page. */
	public boolean hasRoomFor(String title, String first) {
		return lines + 1 + lines(title) + 1 + Math.min(TOGETHER, lines(first)) <= LINES;
	}

	/** Goes on to a new page. */
	public Pages turn() {
		if (!page.toString().isBlank()) pages.add(page.toString().stripTrailing());
		page.setLength(0);
		lines = 0;
		return this;
	}

	/** At most {@link #MOST} pages. */
	public List<String> done() {
		List<String> all = all();
		return all.subList(0, Math.min(all.size(), MOST));
	}

	/** However many there are. */
	public List<String> all() {
		turn();
		return List.copyOf(pages);
	}

	/** How many lines the text takes up. */
	static int lines(String text) {
		int count = 0;
		for (String line : text.split("\n", -1)) {
			count++;
			StringBuilder shown = new StringBuilder();
			for (String word : line.split(" ")) {
				if (!shown.isEmpty() && width(shown + " " + word) > WIDTH) {
					count++;
					shown.setLength(0);
				}
				if (!shown.isEmpty()) shown.append(' ');
				shown.append(word);
			}
		}
		return count;
	}

	static int width(String text) {
		return text.chars().map(c -> switch (c) {
			case 'i', '!', '.', ',', ':', ';', '|', '\'' -> 2;
			case 'l', '`' -> 3;
			case 'I', 't', ' ', '"', '(', ')', '[', ']' -> 4;
			case 'f', 'k' -> 5;
			default -> 6;
		}).sum();
	}
}
