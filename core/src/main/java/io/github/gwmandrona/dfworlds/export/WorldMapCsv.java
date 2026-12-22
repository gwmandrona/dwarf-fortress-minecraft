package io.github.gwmandrona.dfworlds.export;

import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.WorldTile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reads world_map.csv. Columns are found by name, so a version that adds or moves some still works. */
record WorldMapCsv(int width, int height, List<WorldTile> tiles) {
	private static final String MARKER = "DFHACK_WORLD_MAP";
	private static final int LAKE = 1;
	private static final int RIVER = 2;
	private static final int ROAD = 4;

	static WorldMapCsv read(InputStream in) throws IOException {
		BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
		String first = reader.readLine();
		String[] header = first == null ? new String[0] : first.split(",");
		if (header.length < 4 || !header[0].equals(MARKER)) {
			throw new IOException("this is not a DFHack world map");
		}
		int width = number(header[2]);
		int height = number(header[3]);
		String names = reader.readLine();
		if (names == null || width <= 0 || height <= 0) {
			throw new IOException("the map is empty");
		}
		Map<String, Integer> columns = new HashMap<>();
		for (String name : names.split(",")) {
			columns.put(name.strip(), columns.size());
		}

		WorldTile[] tiles = new WorldTile[width * height];
		int count = 0;
		String line;
		while ((line = reader.readLine()) != null) {
			if (line.isBlank()) {
				continue;
			}
			Row row = new Row(columns, line.split(","));
			int x = row.get("x");
			int y = row.get("y");
			if (x < 0 || x >= width || y < 0 || y >= height || tiles[y * width + x] != null) {
				throw new IOException("unexpected tile " + x + "," + y);
			}
			int flags = row.get("flags");
			WorldTile.Peak peak = switch (row.get("peak")) {
				case 1 -> WorldTile.Peak.MOUNTAIN;
				case 2 -> WorldTile.Peak.VOLCANO;
				default -> WorldTile.Peak.NONE;
			};
			tiles[y * width + x] = new WorldTile(x, y, Biome.byNumber(row.get("biome_type")), row.get("evilness"),
				row.get("savagery"), row.get("elevation"), (flags & LAKE) != 0, (flags & RIVER) != 0, (flags & ROAD) != 0,
				row.get("volcanism"), peak, row.get("river_dirs"));
			count++;
		}
		if (count != tiles.length) {
			throw new IOException("expected " + tiles.length + " tiles but found " + count + ", so the export may not have finished");
		}
		return new WorldMapCsv(width, height, Arrays.asList(tiles));
	}

	private static int number(String text) throws IOException {
		try {
			return Integer.parseInt(text.strip());
		} catch (NumberFormatException e) {
			throw new IOException("\"" + text + "\" is not a number", e);
		}
	}

	private record Row(Map<String, Integer> columns, String[] values) {
		int get(String column) throws IOException {
			Integer index = columns.get(column);
			if (index == null || index >= values.length) {
				throw new IOException("a tile has no " + column);
			}
			return number(values[index]);
		}
	}
}
