package io.github.gwmandrona.dfworlds.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Who holds which land, as far as one player knows. A grid laid over the whole world, row by row from the north-west.
 *
 * @param realms civilizations that hold land on this map
 * @param runs   the grid in pairs: an index into {@code realms} or -1, then how many cells in a row have it
 */
public record Borders(int width, int height, List<Realm> realms, List<Integer> runs) {
	public static final Borders NONE = new Borders(0, 0, List.of(), List.of());

	/** @param rgb the color of its ink on the map */
	public record Realm(String name, int rgb) {
	}

	static Borders of(int width, int height, List<Realm> realms, int[] cells) {
		List<Integer> runs = new ArrayList<>();
		for (int i = 0, start = 0; i < cells.length; i++) {
			if (i + 1 == cells.length || cells[i + 1] != cells[i]) {
				runs.add(cells[i]);
				runs.add(i + 1 - start);
				start = i + 1;
			}
		}
		return new Borders(width, height, List.copyOf(realms), List.copyOf(runs));
	}

	/** The grid with an index into {@link #realms} for each cell, or -1 where nobody rules or the player knows of nobody. */
	public int[] cells() {
		int[] cells = new int[width * height];
		int at = 0;
		for (int i = 0; i + 1 < runs.size(); i += 2) {
			int end = Math.min(cells.length, at + runs.get(i + 1));
			int realm = runs.get(i) < realms.size() ? runs.get(i) : -1;
			while (at < end) cells[at++] = realm;
		}
		while (at < cells.length) cells[at++] = -1;
		return cells;
	}
}
