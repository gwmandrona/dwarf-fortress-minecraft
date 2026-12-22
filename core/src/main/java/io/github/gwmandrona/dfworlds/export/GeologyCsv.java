package io.github.gwmandrona.dfworlds.export;

import io.github.gwmandrona.dfworlds.model.RockLayers;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Reads geology.csv, which the mod's own DFHack script writes. The script describes the format. */
final class GeologyCsv {
	private static final String MARKER = "DFWORLDS_GEOLOGY";
	private static final String VERSION = "1";

	private GeologyCsv() {
	}

	static RockLayers read(InputStream in, int width, int height) throws IOException {
		BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
		String first = reader.readLine();
		String[] header = first == null ? new String[0] : first.split(",");
		if (header.length < 4 || !header[0].equals(MARKER)) {
			throw new IOException("this was not made by dfworlds-geology");
		}
		if (!header[1].equals(VERSION)) {
			throw new IOException("this was made by another version of dfworlds-geology");
		}
		if (number(header, 2) != width || number(header, 3) != height) {
			throw new IOException("this belongs to a world of another size");
		}
		List<List<RockLayers.Layer>> profiles = new ArrayList<>();
		Integer[] tiles = new Integer[width * height];
		boolean ended = false;
		String line;
		while ((line = reader.readLine()) != null) {
			String[] row = line.strip().split(",");
			switch (row[0]) {
				case "layer" -> {
					int profile = number(row, 1);
					// Profiles come in order, but one without layers has no rows.
					while (profiles.size() <= profile && profiles.size() < Short.MAX_VALUE) {
						profiles.add(new ArrayList<>());
					}
					List<RockLayers.Layer> layers = item(profiles, profile, line);
					if (number(row, 2) != layers.size()) {
						throw new IOException("a layer is missing before \"" + line + "\"");
					}
					layers.add(new RockLayers.Layer(text(row, 3), text(row, 4), number(row, 5), number(row, 6), List.of()));
				}
				case "vein" -> {
					List<RockLayers.Layer> layers = item(profiles, number(row, 1), line);
					int index = number(row, 2);
					RockLayers.Layer layer = item(layers, index, line);
					List<RockLayers.Vein> veins = new ArrayList<>(layer.veins());
					veins.add(new RockLayers.Vein(text(row, 3), text(row, 4), number(row, 5), number(row, 6)));
					layers.set(index, new RockLayers.Layer(layer.type(), layer.stone(), layer.top(), layer.bottom(), veins));
				}
				case "tile" -> {
					int x = number(row, 1);
					int y = number(row, 2);
					if (x < 0 || x >= width || y < 0 || y >= height || tiles[y * width + x] != null) {
						throw new IOException("unexpected tile " + x + "," + y);
					}
					tiles[y * width + x] = number(row, 3);
				}
				case "end" -> ended = true;
				default -> {
					// The rows that name the columns, and anything a later script adds.
				}
			}
		}
		if (!ended || Arrays.asList(tiles).contains(null)) {
			throw new IOException("the file is cut off");
		}
		return new RockLayers(profiles, Arrays.asList(tiles));
	}

	private static <T> T item(List<T> list, int index, String line) throws IOException {
		if (index < 0 || index >= list.size()) {
			throw new IOException("\"" + line + "\" is out of place");
		}
		return list.get(index);
	}

	private static String text(String[] row, int column) throws IOException {
		if (column >= row.length) {
			throw new IOException("\"" + String.join(",", row) + "\" is cut off");
		}
		return row[column].strip();
	}

	private static int number(String[] row, int column) throws IOException {
		String text = text(row, column);
		try {
			return Integer.parseInt(text);
		} catch (NumberFormatException e) {
			throw new IOException("\"" + text + "\" is not a number", e);
		}
	}
}
