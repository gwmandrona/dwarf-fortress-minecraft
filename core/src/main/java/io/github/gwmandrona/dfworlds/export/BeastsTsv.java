package io.github.gwmandrona.dfworlds.export;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Reads beasts.tsv, which the mod's own DFHack script writes. The script describes the format. */
final class BeastsTsv {
	private static final String MARKER = "DFWORLDS_BEASTS";
	private static final String VERSION = "1";

	private BeastsTsv() {
	}

	/** The descriptions by creature id. */
	static Map<String, String> read(InputStream in) throws IOException {
		BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
		String first = reader.readLine();
		String[] header = first == null ? new String[0] : first.strip().split("\t");
		if (header.length < 2 || !header[0].equals(MARKER)) {
			throw new IOException("this was not made by dfworlds-beasts");
		}
		if (!header[1].equals(VERSION)) {
			throw new IOException("this was made by another version of dfworlds-beasts");
		}
		Map<String, String> descriptions = new HashMap<>();
		String line;
		while ((line = reader.readLine()) != null) {
			String[] row = line.strip().split("\t");
			if (row[0].equals("end")) {
				return descriptions;
			}
			if (row[0].equals("beast") && row.length >= 3) {
				descriptions.put(row[1], row[2]);
			}
		}
		throw new IOException("the file is cut off");
	}
}
