package io.github.gwmandrona.dfworlds.export;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * The files of one export. DFHack names them after the save folder and the date in the world, for example
 * {@code region1-00125-01-01-world_map.csv}.
 *
 * @param prefix      the shared start of the file names, such as {@code region1-00125-01-01}
 * @param legends     the game's own export
 * @param legendsPlus DFHack's additions to it
 * @param worldMap    DFHack's map tiles
 * @param geology     rock layers from the mod's own DFHack script, or null, because this file is optional
 * @param beasts      what the beasts look like, from another script of the mod, or null in the same way
 */
record ExportFiles(String name, String prefix, Path legends, Path legendsPlus, Path worldMap, Path geology, Path beasts, FileTime modified) {
	static final String LEGENDS = "-legends.xml";
	static final String LEGENDS_PLUS = "-legends_plus.xml";
	static final String WORLD_MAP = "-world_map.csv";
	static final String GEOLOGY = "-geology.csv";
	static final String BEASTS = "-beasts.tsv";

	/** Finds the exports in the folder and in the folders directly inside it, newest first. */
	static List<ExportFiles> findAll(Path folder) throws IOException {
		List<ExportFiles> found = new ArrayList<>();
		if (!Files.isDirectory(folder)) {
			return found;
		}
		found.addAll(findIn(folder, null));
		for (Path child : list(folder)) {
			if (Files.isDirectory(child)) {
				List<ExportFiles> inside = findIn(child, child.getFileName().toString());
				// A folder is one world, so if it was exported more than once, the newest export is the one to use.
				inside.stream().max(Comparator.comparing(ExportFiles::modified)).ifPresent(found::add);
			}
		}
		found.sort(Comparator.comparing(ExportFiles::modified).reversed());
		return found;
	}

	private static List<ExportFiles> findIn(Path folder, String name) throws IOException {
		Map<String, Path[]> byPrefix = new HashMap<>();
		for (Path file : list(folder)) {
			String fileName = file.getFileName().toString();
			String[] endings = {LEGENDS, LEGENDS_PLUS, WORLD_MAP, GEOLOGY, BEASTS};
			for (int i = 0; i < endings.length; i++) {
				if (fileName.endsWith(endings[i])) {
					String prefix = fileName.substring(0, fileName.length() - endings[i].length());
					byPrefix.computeIfAbsent(prefix, key -> new Path[5])[i] = file;
				}
			}
		}
		List<ExportFiles> found = new ArrayList<>();
		for (Map.Entry<String, Path[]> entry : byPrefix.entrySet()) {
			Path[] files = entry.getValue();
			if (files[0] == null && files[1] == null && files[2] == null) {
				continue;
			}
			FileTime modified = FileTime.fromMillis(0);
			for (Path file : files) {
				if (file != null && Files.getLastModifiedTime(file).compareTo(modified) > 0) {
					modified = Files.getLastModifiedTime(file);
				}
			}
			found.add(new ExportFiles(name == null ? entry.getKey() : name, entry.getKey(), files[0], files[1], files[2], files[3], files[4], modified));
		}
		return found;
	}

	private static List<Path> list(Path folder) throws IOException {
		try (Stream<Path> children = Files.list(folder)) {
			return children.sorted().toList();
		}
	}
}
