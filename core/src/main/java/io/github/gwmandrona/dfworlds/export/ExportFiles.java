package io.github.gwmandrona.dfworlds.export;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

/**
 * The files of one export. DFHack names them after the save folder and the date in the world, for example
 * {@code region1-00125-01-01-world_map.csv}.
 *
 * @param name     what the world goes by in the library
 * @param prefix   the shared start of the file names, such as {@code region1-00125-01-01}
 * @param files    how to open each file, by the end of its name
 * @param modified when the newest of them was made, in milliseconds since 1970
 */
record ExportFiles(String name, String prefix, Map<String, Source> files, long modified) {
	/** The game's own export. */
	static final String LEGENDS = "-legends.xml";
	/** DFHack's additions to it. */
	static final String LEGENDS_PLUS = "-legends_plus.xml";
	/** DFHack's map tiles. */
	static final String WORLD_MAP = "-world_map.csv";
	/** Rock layers from the mod's own DFHack script. Optional. */
	static final String GEOLOGY = "-geology.csv";
	/** What the beasts look like, from another script of the mod. Optional too. */
	static final String BEASTS = "-beasts.tsv";
	private static final List<String> NEEDED = List.of(LEGENDS, LEGENDS_PLUS, WORLD_MAP);
	private static final List<String> ENDINGS = List.of(LEGENDS, LEGENDS_PLUS, WORLD_MAP, GEOLOGY, BEASTS);
	private static final String ZIP = ".zip";

	interface Source {
		InputStream open() throws IOException;
	}

	/** The file with this ending, or null if the export has none. */
	Source file(String ending) {
		return files.get(ending);
	}

	/** The names of files that the mod cannot do without. */
	List<String> missing() {
		return NEEDED.stream().filter(ending -> !files.containsKey(ending)).map(ending -> prefix + ending).toList();
	}

	/** Finds the exports in the folder, in the folders directly inside it and in its zip files, newest first. */
	static List<ExportFiles> findAll(Path folder) throws IOException {
		List<ExportFiles> found = new ArrayList<>();
		if (!Files.isDirectory(folder)) {
			return found;
		}
		List<Path> children = list(folder);
		found.addAll(findIn(children, null));
		for (Path child : children) {
			if (Files.isDirectory(child)) {
				// A folder is one world, so if it was exported more than once, the newest export is the one to use.
				newest(findIn(list(child), child.getFileName().toString())).ifPresent(found::add);
			}
		}
		Set<String> names = new HashSet<>(found.stream().map(ExportFiles::name).toList());
		for (Path child : children) {
			String fileName = child.getFileName().toString();
			if (!fileName.toLowerCase(Locale.ROOT).endsWith(ZIP) || !Files.isRegularFile(child)) {
				continue;
			}
			String name = fileName.substring(0, fileName.length() - ZIP.length());
			// Whoever unpacked a zip often leaves it lying next to the folder.
			if (!names.contains(name)) {
				newest(findInZip(child, name)).ifPresent(found::add);
			}
		}
		found.sort(Comparator.comparingLong(ExportFiles::modified).reversed());
		return found;
	}

	/** Reads an export that is packed in the mod itself. */
	static ExportFiles builtIn(String name, String resource) throws IOException {
		Source zip = () -> {
			InputStream stream = ExportFiles.class.getResourceAsStream(resource);
			if (stream == null) {
				throw new IOException("the mod is missing its built-in world " + resource);
			}
			return stream;
		};
		Collector collector = new Collector(name);
		try (ZipInputStream in = new ZipInputStream(zip.open())) {
			ZipEntry entry;
			while ((entry = in.getNextEntry()) != null) {
				String path = entry.getName();
				collector.add(fileName(path), 0, () -> {
					ZipInputStream packed = new ZipInputStream(zip.open());
					ZipEntry next;
					while ((next = packed.getNextEntry()) != null) {
						if (next.getName().equals(path)) {
							return packed;
						}
					}
					packed.close();
					throw new IOException(path + " is gone from " + resource);
				});
			}
		}
		return newest(collector.found()).orElseThrow(() -> new IOException("there is no export in " + resource));
	}

	private static Optional<ExportFiles> newest(List<ExportFiles> found) {
		return found.stream().max(Comparator.comparingLong(ExportFiles::modified));
	}

	private static List<ExportFiles> findIn(List<Path> children, String name) throws IOException {
		Collector collector = new Collector(name);
		for (Path file : children) {
			if (Files.isRegularFile(file)) {
				collector.add(file.getFileName().toString(), Files.getLastModifiedTime(file).toMillis(), () -> Files.newInputStream(file));
			}
		}
		return collector.found();
	}

	/** A zip can hold the files directly or in a folder. One that cannot be read is no export. */
	private static List<ExportFiles> findInZip(Path file, String name) {
		Collector collector = new Collector(name);
		try (ZipFile zip = new ZipFile(file.toFile())) {
			for (ZipEntry entry : Collections.list(zip.entries())) {
				String path = entry.getName();
				collector.add(fileName(path), Math.max(0, entry.getTime()), () -> open(file, path));
			}
		} catch (IOException e) {
			return List.of();
		}
		return collector.found();
	}

	private static InputStream open(Path file, String path) throws IOException {
		ZipFile zip = new ZipFile(file.toFile());
		try {
			ZipEntry entry = zip.getEntry(path);
			if (entry == null) {
				throw new IOException(path + " is gone from " + file.getFileName());
			}
			return new FilterInputStream(zip.getInputStream(entry)) {
				@Override
				public void close() throws IOException {
					zip.close();
				}
			};
		} catch (IOException | RuntimeException e) {
			zip.close();
			throw e;
		}
	}

	private static String fileName(String path) {
		return path.substring(path.lastIndexOf('/') + 1);
	}

	private static List<Path> list(Path folder) throws IOException {
		try (Stream<Path> children = Files.list(folder)) {
			return children.sorted().toList();
		}
	}

	/** Sorts files into exports by the start of their names. */
	private static final class Collector {
		private final String name;
		private final Map<String, Map<String, Source>> byPrefix = new HashMap<>();
		private final Map<String, Long> modified = new HashMap<>();

		/** @param name for whatever is found, or null to go by the file names */
		Collector(String name) {
			this.name = name;
		}

		void add(String fileName, long time, Source source) {
			// macOS puts a second, hidden file for each one into a zip.
			if (fileName.startsWith("._")) {
				return;
			}
			for (String ending : ENDINGS) {
				if (fileName.endsWith(ending)) {
					String prefix = fileName.substring(0, fileName.length() - ending.length());
					byPrefix.computeIfAbsent(prefix, key -> new HashMap<>()).put(ending, source);
					modified.merge(prefix, time, Math::max);
				}
			}
		}

		List<ExportFiles> found() {
			List<ExportFiles> found = new ArrayList<>();
			byPrefix.forEach((prefix, files) -> {
				if (NEEDED.stream().anyMatch(files::containsKey)) {
					found.add(new ExportFiles(name == null ? prefix : name, prefix, Map.copyOf(files), modified.get(prefix)));
				}
			});
			return found;
		}
	}
}
