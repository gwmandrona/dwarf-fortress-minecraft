package io.github.gwmandrona.dfworlds.export;

import io.github.gwmandrona.dfworlds.model.DfWorld;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds exports. Each one is a folder inside the library folder, or loose files directly in it, and goes by its folder's
 * name. Loose files go by the start of their file names. A small made-up world called "sample" is always there.
 */
public final class ExportLibrary {
	public static final String SAMPLE = "sample";

	private final Path folder;
	private final Map<String, DfWorld> loaded = new HashMap<>();

	public ExportLibrary(Path folder) {
		this.folder = folder;
	}

	public void createFolder() {
		try {
			Files.createDirectories(folder);
		} catch (IOException e) {
			throw new UncheckedIOException("Could not create " + folder, e);
		}
	}

	/** Every export, newest first, with the sample last. */
	public List<String> names() {
		List<String> names = new ArrayList<>(find().stream().map(ExportFiles::name).toList());
		names.add(SAMPLE);
		return names;
	}

	/** The newest export, or the sample if there is none. */
	public String defaultName() {
		return names().getFirst();
	}

	/** Loads the export the first time, then returns the same world again. */
	public synchronized DfWorld load(String name) {
		DfWorld world = loaded.get(name);
		if (world == null) {
			try {
				world = read(name);
			} catch (IOException e) {
				throw new UncheckedIOException("Could not read the Dwarf Fortress export \"" + name + "\": " + e.getMessage(), e);
			}
			loaded.put(name, world);
		}
		return world;
	}

	/** Whether the export comes with rock layers, without loading it. */
	public boolean hasGeology(String name) {
		return find().stream().filter(files -> files.name().equals(name)).findFirst().map(files -> files.geology() != null)
			.orElse(false);
	}

	private DfWorld read(String name) throws IOException {
		for (ExportFiles files : find()) {
			if (files.name().equals(name)) {
				return ExportReader.read(files);
			}
		}
		if (name.equals(SAMPLE)) {
			return ExportReader.readSample();
		}
		throw new IOException("there is no such export in " + folder);
	}

	private List<ExportFiles> find() {
		try {
			return ExportFiles.findAll(folder);
		} catch (IOException e) {
			throw new UncheckedIOException("Could not look for exports in " + folder, e);
		}
	}
}
