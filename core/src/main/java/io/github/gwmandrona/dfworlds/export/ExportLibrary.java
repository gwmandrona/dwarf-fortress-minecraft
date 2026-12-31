package io.github.gwmandrona.dfworlds.export;

import io.github.gwmandrona.dfworlds.genesis.Genesis;
import io.github.gwmandrona.dfworlds.genesis.WorldFile;
import io.github.gwmandrona.dfworlds.model.DfWorld;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Finds exports. The player's own are folders or zip files inside the library folder, or loose files directly in it. They
 * go by the name of their folder or zip, and loose files by the start of their file names. The worlds that come with the
 * mod are always there too: ready-made ones, whose names start with {@link #BUILT_IN}, and a small made-up one called
 * "sample".
 *
 * <p>A world that the mod makes itself goes by {@link #NEW}, the version of what made it, and its number. It is made when it is
 * asked for, unless the saved game that is open keeps a copy.
 */
public final class ExportLibrary {
	public static final String SAMPLE = "sample";
	/** No folder can have a name with a slash in it, so these never clash with the player's own. */
	public static final String BUILT_IN = "built-in/";
	/** Worlds that the mod makes up. */
	public static final String NEW = "new/";
	/** In the folder of each saved game that plays in one of those. */
	private static final String KEPT = "dfworlds-world.bin";
	private static final String SHELF = "/dfworlds/worlds/";

	/**
	 * A world to choose from.
	 *
	 * @param name  what the library and saved games know it by
	 * @param title what to call it before it has been read
	 * @param about a line on what makes it worth playing, or an empty string for the player's own
	 */
	public record Listing(String name, String title, String about) {
		public boolean isBuiltIn() {
			return name.equals(SAMPLE) || name.startsWith(BUILT_IN);
		}
	}

	private final Path folder;
	private final String shelf;
	private final List<Listing> builtIn;
	private final Map<String, DfWorld> loaded = new HashMap<>();
	/** The folder of the saved game that is open, or null. */
	private Path game;
	private volatile int making;

	public ExportLibrary(Path folder) {
		this(folder, SHELF);
	}

	/** @param shelf where the mod keeps its ready-made worlds */
	ExportLibrary(Path folder, String shelf) {
		this.folder = folder;
		this.shelf = shelf;
		builtIn = readShelf(shelf);
	}

	public Path folder() {
		return folder;
	}

	public void createFolder() {
		try {
			Files.createDirectories(folder);
		} catch (IOException e) {
			throw new UncheckedIOException("Could not create " + folder, e);
		}
	}

	/** What the world that is made from this number goes by. */
	public static String newName(long number) { return NEW + Genesis.VERSION + "/" + number; }

	/** A world that nobody has seen before. */
	public static String another() { return newName(ThreadLocalRandom.current().nextInt(1, 1_000_000_000)); }

	public static boolean isNew(String name) { return name.startsWith(NEW); }

	/** The number that a new world was made from. */
	public static long numberOf(String name) { return Long.parseLong(name.substring(name.lastIndexOf('/') + 1)); }

	/** Tells which saved game is open, so that its own copy of a world is used. @param game its folder, or null once it is closed */
	public synchronized void open(Path game) { this.game = game; }

	/** Puts a copy of this world into the saved game that is open, unless it is there already or not needed. */
	public synchronized void keep(String name) throws IOException {
		if (!isNew(name) || game == null || isKept(name)) return;
		DfWorld world = load(name);
		Files.createDirectories(game);
		WorldFile.write(game.resolve(KEPT), name, world);
	}

	private boolean isKept(String name) {
		if (game == null || !Files.isRegularFile(game.resolve(KEPT))) return false;
		try {
			return WorldFile.nameOf(game.resolve(KEPT)).equals(name);
		} catch (IOException e) {
			return false;
		}
	}

	/** The year that has come in the world that is being made right now, or 0. */
	public int making() { return making; }

	private DfWorld readNew(String name) throws IOException {
		if (isKept(name)) return WorldFile.read(game.resolve(KEPT));
		if (!has(name)) throw new IOException("it was made by another version of the mod, and its file " + KEPT + " is not in the saved game any more");
		try {
			return Genesis.make(numberOf(name), year -> making = year);
		} finally {
			making = 0;
		}
	}

	/** Every world: the player's own, newest first, then the ready-made ones, with the sample last. */
	public List<Listing> listings() {
		List<Listing> listings = new ArrayList<>(find().stream().map(files -> new Listing(files.name(), files.name(), "")).toList());
		listings.addAll(builtIn);
		return listings;
	}

	public List<String> names() {
		return listings().stream().map(Listing::name).toList();
	}

	/** The newest export, or the first world that comes with the mod if there is none. */
	public String defaultName() {
		return names().getFirst();
	}

	/** What a game starts in unless its player chooses: the newest export that has all its files, or else a world that nobody has seen before. */
	public String playableName() {
		return find().stream().filter(files -> files.missing().isEmpty()).map(ExportFiles::name).findFirst().orElseGet(ExportLibrary::another);
	}

	/** Loads the export the first time, then returns the same world again. */
	public synchronized DfWorld load(String name) {
		DfWorld world = loaded.get(name);
		if (world == null) {
			world = peek(name);
			// There is no end to new worlds, so only the last one stays.
			if (isNew(name)) loaded.keySet().removeIf(ExportLibrary::isNew);
			loaded.put(name, world);
		}
		return world;
	}

	/** Reads the export without keeping it, for a look at one world among many. */
	public DfWorld peek(String name) {
		try {
			return read(name);
		} catch (IOException e) {
			throw new UncheckedIOException("Could not read the " + (isNew(name) ? "world" : "Dwarf Fortress export") + " \"" + name + "\": " + e.getMessage(), e);
		}
	}

	public synchronized boolean has(String name) {
		return isNew(name) ? name.matches(NEW + Genesis.VERSION + "/-?\\d{1,19}") || isKept(name) : names().contains(name);
	}

	/** Whether the export comes with rock layers, without loading it. */
	public boolean hasGeology(String name) {
		try {
			ExportFiles files = files(name);
			return files != null && files.file(ExportFiles.GEOLOGY) != null;
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private DfWorld read(String name) throws IOException {
		if (isNew(name)) return readNew(name);
		if (name.equals(SAMPLE) && find().stream().noneMatch(files -> files.name().equals(name))) {
			return ExportReader.readSample();
		}
		ExportFiles files = files(name);
		if (files == null) {
			throw new IOException("there is no such export in " + folder);
		}
		return ExportReader.read(files);
	}

	private ExportFiles files(String name) throws IOException {
		if (name.startsWith(BUILT_IN)) {
			return has(name) ? ExportFiles.builtIn(name, shelf + name.substring(BUILT_IN.length()) + ".zip") : null;
		}
		return find().stream().filter(files -> files.name().equals(name)).findFirst().orElse(null);
	}

	private List<ExportFiles> find() {
		try {
			return ExportFiles.findAll(folder);
		} catch (IOException e) {
			throw new UncheckedIOException("Could not look for exports in " + folder, e);
		}
	}

	/** Each line of the list names a zip, the world's title and what it is like, with bars in between. */
	private static List<Listing> readShelf(String shelf) {
		List<Listing> listings = new ArrayList<>();
		try (InputStream in = ExportLibrary.class.getResourceAsStream(shelf + "list.txt")) {
			if (in == null) {
				throw new IOException("the mod is missing its list of worlds");
			}
			BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
			String line;
			while ((line = reader.readLine()) != null) {
				if (line.isBlank() || line.startsWith("#")) {
					continue;
				}
				String[] parts = line.split("\\|");
				String name = parts[0].strip();
				listings.add(new Listing(name.equals(SAMPLE) ? SAMPLE : BUILT_IN + name, parts[1].strip(), parts[2].strip()));
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return List.copyOf(listings);
	}
}
