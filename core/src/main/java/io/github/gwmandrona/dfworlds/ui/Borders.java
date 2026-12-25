package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.model.Coord;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Who holds which land, as far as one player knows. A grid laid over the whole world, row by row from the north-west.
 *
 * @param realms civilizations that hold land on this map
 * @param runs   the grid in pairs: an index into {@code realms} or -1, then how many cells in a row have it
 */
public record Borders(int width, int height, List<Realm> realms, List<Integer> runs) {
	public static final Borders NONE = new Borders(0, 0, List.of(), List.of());

	/** Whole world tiles that are marked on top. */
	public record Land(String name, int rgb, Set<Coord> tiles) {
	}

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

	/** The same with these lands on top. The world is this many tiles wide and high. */
	public Borders with(List<Land> lands, int tilesWide, int tilesHigh) {
		if (lands.isEmpty()) return this;
		boolean blank = realms.isEmpty();
		// Two cells are enough where nothing else is drawn.
		int wide = blank ? tilesWide * 2 : width, high = blank ? tilesHigh * 2 : height;
		int[] cells = blank ? new int[wide * high] : cells();
		if (blank) Arrays.fill(cells, -1);
		List<Realm> all = new ArrayList<>(realms);
		for (Land land : lands) {
			for (int i = 0; i < cells.length; i++) {
				if (land.tiles.contains(new Coord(i % wide * tilesWide / wide, i / wide * tilesHigh / high))) cells[i] = all.size();
			}
			all.add(new Realm(land.name, land.rgb));
		}
		return of(wide, high, all, cells);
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
