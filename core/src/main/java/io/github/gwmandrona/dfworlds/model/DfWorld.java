package io.github.gwmandrona.dfworlds.model;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/** A whole exported world. It does not change after it is loaded, so any thread can read it. */
public final class DfWorld {
	/** The parts of a world, for the reader and for tests to fill in. */
	public static final class Builder {
		public String name = "";
		public String englishName = "";
		public int width;
		public int height;
		public int currentYear;
		/** Row by row, so the tile at (x, y) is number y * width + x. */
		public List<WorldTile> tiles = List.of();
		/** Null if the export has no geology file. */
		public RockLayers geology;
		public List<Region> regions = List.of();
		public List<UndergroundRegion> undergroundRegions = List.of();
		public List<Landmass> landmasses = List.of();
		public List<MountainPeak> mountainPeaks = List.of();
		public List<River> rivers = List.of();
		public List<WorldConstruction> constructions = List.of();
		public List<Creature> creatures = List.of();
		public List<Site> sites = List.of();
		public List<Entity> entities = List.of();
		public List<HistoricalFigure> figures = List.of();
		public List<Artifact> artifacts = List.of();
		public List<HistoricalEvent> events = List.of();
		public List<EventCollection> eventCollections = List.of();
		public List<Era> eras = List.of();
		public List<WrittenContent> writtenContents = List.of();

		public DfWorld build() {
			return new DfWorld(this);
		}
	}

	private final String name;
	private final String englishName;
	private final int width;
	private final int height;
	private final int currentYear;
	private final List<WorldTile> tiles;
	private final Optional<RockLayers> geology;
	private final Map<Integer, Region> regions;
	private final List<UndergroundRegion> undergroundRegions;
	private final List<Landmass> landmasses;
	private final List<MountainPeak> mountainPeaks;
	private final List<River> rivers;
	private final Map<Integer, WorldConstruction> constructions;
	private final Map<String, Creature> creatures;
	private final Map<Integer, Site> sites;
	private final Map<Integer, Entity> entities;
	private final Map<Integer, HistoricalFigure> figures;
	private final Map<Integer, Artifact> artifacts;
	private final Map<Integer, HistoricalEvent> events;
	private final Map<Integer, EventCollection> eventCollections;
	private final List<Era> eras;
	private final Map<Integer, WrittenContent> writtenContents;

	private DfWorld(Builder from) {
		if (from.tiles.size() != from.width * from.height) {
			throw new IllegalArgumentException("Expected " + from.width + " x " + from.height + " map tiles but got " + from.tiles.size());
		}
		name = from.name;
		englishName = from.englishName;
		width = from.width;
		height = from.height;
		currentYear = from.currentYear;
		tiles = List.copyOf(from.tiles);
		geology = Optional.ofNullable(from.geology);
		regions = index(from.regions, Region::id);
		undergroundRegions = List.copyOf(from.undergroundRegions);
		landmasses = List.copyOf(from.landmasses);
		mountainPeaks = List.copyOf(from.mountainPeaks);
		rivers = List.copyOf(from.rivers);
		constructions = index(from.constructions, WorldConstruction::id);
		creatures = index(from.creatures, Creature::id);
		sites = index(from.sites, Site::id);
		entities = index(from.entities, Entity::id);
		figures = index(from.figures, HistoricalFigure::id);
		artifacts = index(from.artifacts, Artifact::id);
		events = index(from.events, HistoricalEvent::id);
		eventCollections = index(from.eventCollections, EventCollection::id);
		eras = List.copyOf(from.eras);
		writtenContents = index(from.writtenContents, WrittenContent::id);
	}

	private static <K, V> Map<K, V> index(List<V> items, Function<V, K> key) {
		Map<K, V> map = new LinkedHashMap<>();
		for (V item : items) {
			map.put(key.apply(item), item);
		}
		return Collections.unmodifiableMap(map);
	}

	/** The name in its own language. */
	public String name() {
		return name;
	}

	/** The name translated into English. */
	public String englishName() {
		return englishName;
	}

	/** In world tiles, or 0 if the export had no map. */
	public int width() {
		return width;
	}

	public int height() {
		return height;
	}

	/** The rock under each tile, or empty if the player did not run the mod's DFHack script. */
	public Optional<RockLayers> geology() {
		return geology;
	}

	/** The year the world was exported. */
	public int currentYear() {
		return currentYear;
	}

	/** The tile at the position. Positions off the map give the nearest tile on its edge. */
	public WorldTile tile(int x, int y) {
		return tiles.get(Math.clamp(y, 0, height - 1) * width + Math.clamp(x, 0, width - 1));
	}

	public List<WorldTile> tiles() {
		return tiles;
	}

	public Collection<Region> regions() {
		return regions.values();
	}

	public List<UndergroundRegion> undergroundRegions() {
		return undergroundRegions;
	}

	public List<Landmass> landmasses() {
		return landmasses;
	}

	public List<MountainPeak> mountainPeaks() {
		return mountainPeaks;
	}

	public List<River> rivers() {
		return rivers;
	}

	public Collection<WorldConstruction> constructions() {
		return constructions.values();
	}

	public Collection<Creature> creatures() {
		return creatures.values();
	}

	public Collection<Site> sites() {
		return sites.values();
	}

	public Collection<Entity> entities() {
		return entities.values();
	}

	public Collection<HistoricalFigure> figures() {
		return figures.values();
	}

	public Collection<Artifact> artifacts() {
		return artifacts.values();
	}

	/** In the order they happened. */
	public Collection<HistoricalEvent> events() {
		return events.values();
	}

	public Collection<EventCollection> eventCollections() {
		return eventCollections.values();
	}

	public List<Era> eras() {
		return eras;
	}

	public Collection<WrittenContent> writtenContents() {
		return writtenContents.values();
	}

	// Lookups by id. Each gives null if there is no such record, which includes the id -1.

	/** Takes the upper-case id, such as DWARF. */
	public Creature creature(String id) {
		return creatures.get(id);
	}

	public Region region(int id) {
		return regions.get(id);
	}

	public Site site(int id) {
		return sites.get(id);
	}

	public Entity entity(int id) {
		return entities.get(id);
	}

	public HistoricalFigure figure(int id) {
		return figures.get(id);
	}

	public Artifact artifact(int id) {
		return artifacts.get(id);
	}

	public HistoricalEvent event(int id) {
		return events.get(id);
	}

	public EventCollection eventCollection(int id) {
		return eventCollections.get(id);
	}

	public WrittenContent writtenContent(int id) {
		return writtenContents.get(id);
	}

	public String summary() {
		return "%s, \"%s\", in the year %d: %d x %d tiles, %d sites, %d groups, %d figures, %d artifacts and %d events".formatted(
			name, englishName, currentYear, width, height, sites.size(), entities.size(), figures.size(), artifacts.size(), events.size());
	}
}
