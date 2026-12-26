package io.github.gwmandrona.dfworlds.export;

import io.github.gwmandrona.dfworlds.curse.Masquerade;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.Creature;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Era;
import io.github.gwmandrona.dfworlds.model.EventCollection;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Landmass;
import io.github.gwmandrona.dfworlds.model.MountainPeak;
import io.github.gwmandrona.dfworlds.model.Region;
import io.github.gwmandrona.dfworlds.model.River;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.Structure;
import io.github.gwmandrona.dfworlds.model.UndergroundRegion;
import io.github.gwmandrona.dfworlds.model.WorldConstruction;
import io.github.gwmandrona.dfworlds.model.WrittenContent;

import io.github.gwmandrona.dfworlds.plot.Intrigue;
import io.github.gwmandrona.dfworlds.season.Occasion;
import io.github.gwmandrona.dfworlds.story.Beasts;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Turns the three export files into a {@link DfWorld}.
 *
 * <p>DFHack's file is held in memory first, then the game's file is read past it, joining records by id. So memory use
 * depends mostly on the size of legends_plus.xml.
 */
final class ExportReader implements LegendsXml.Handler {
	private static final String SPEAKS = "has_any_intelligent_speaks";
	private static final Pattern DATE = Pattern.compile("-(\\d{5,})-\\d{2}-\\d{2}$");

	interface Source {
		InputStream open() throws IOException;
	}

	private final DfWorld.Builder world = new DfWorld.Builder();
	private final Map<String, Map<Integer, Node>> plus = new HashMap<>();
	private boolean readingPlus = true;

	private final List<Region> regions = new ArrayList<>();
	private final List<UndergroundRegion> undergroundRegions = new ArrayList<>();
	private final List<Landmass> landmasses = new ArrayList<>();
	private final List<MountainPeak> peaks = new ArrayList<>();
	private final List<River> rivers = new ArrayList<>();
	private final List<WorldConstruction> constructions = new ArrayList<>();
	private final List<Creature> creatures = new ArrayList<>();
	/** Creature ids of animals. Empty if the export does not say what can speak. */
	private Set<String> speechless;
	/** What a kind of creature looks like, by its id. */
	private Map<String, String> descriptions = Map.of();
	private final List<Site> sites = new ArrayList<>();
	private final List<Entity> entities = new ArrayList<>();
	private final List<HistoricalFigure> figures = new ArrayList<>();
	private final List<Artifact> artifacts = new ArrayList<>();
	private final List<HistoricalEvent> events = new ArrayList<>();
	private final List<EventCollection> collections = new ArrayList<>();
	private final List<Era> eras = new ArrayList<>();
	private final List<WrittenContent> writtenContents = new ArrayList<>();
	private final List<Masquerade.Identity> identities = new ArrayList<>();

	private ExportReader() {
	}

	static DfWorld read(ExportFiles files) throws IOException {
		List<String> missing = new ArrayList<>();
		if (files.legends() == null) {
			missing.add(files.prefix() + ExportFiles.LEGENDS);
		}
		if (files.legendsPlus() == null) {
			missing.add(files.prefix() + ExportFiles.LEGENDS_PLUS);
		}
		if (files.worldMap() == null) {
			missing.add(files.prefix() + ExportFiles.WORLD_MAP + " (needs DFHack 53.16-r2 or newer)");
		}
		if (!missing.isEmpty()) {
			throw new IOException("missing " + String.join(" and ", missing));
		}
		return new ExportReader().read(files.prefix(), source(files.legends()), source(files.legendsPlus()), source(files.worldMap()),
			files.geology() == null ? null : source(files.geology()), files.beasts() == null ? null : source(files.beasts()));
	}

	static DfWorld readSample() throws IOException {
		String prefix = "sample-00125-01-01";
		return new ExportReader().read(prefix, resource(prefix + ExportFiles.LEGENDS),
			resource(prefix + ExportFiles.LEGENDS_PLUS), resource(prefix + ExportFiles.WORLD_MAP), null, null);
	}

	private static Source source(Path file) {
		return () -> Files.newInputStream(file);
	}

	private static Source resource(String name) {
		return () -> {
			InputStream stream = ExportReader.class.getResourceAsStream("/dfworlds/sample/" + name);
			if (stream == null) {
				throw new IOException("the built-in sample is missing " + name);
			}
			return stream;
		};
	}

	private DfWorld read(String prefix, Source legends, Source legendsPlus, Source worldMap, Source geology, Source beasts) throws IOException {
		try (InputStream in = worldMap.open()) {
			WorldMapCsv map = WorldMapCsv.read(in);
			world.width = map.width();
			world.height = map.height();
			world.tiles = map.tiles();
		} catch (IOException e) {
			throw new IOException("world_map.csv: " + e.getMessage(), e);
		}
		if (geology != null) {
			try (InputStream in = geology.open()) {
				world.geology = GeologyCsv.read(in, world.width, world.height);
			} catch (IOException e) {
				throw new IOException("geology.csv: " + e.getMessage(), e);
			}
		}
		if (beasts != null) {
			try (InputStream in = beasts.open()) {
				descriptions = BeastsTsv.read(in);
			} catch (IOException e) {
				throw new IOException("beasts.tsv: " + e.getMessage(), e);
			}
		}
		try (InputStream in = legendsPlus.open()) {
			LegendsXml.read(in, this);
		} catch (IOException e) {
			throw new IOException("legends_plus.xml: " + e.getMessage(), e);
		}
		readingPlus = false;
		try (InputStream in = legends.open()) {
			LegendsXml.read(in, this);
		} catch (IOException e) {
			throw new IOException("legends.xml: " + e.getMessage(), e);
		}
		// Whatever is left was only in DFHack's file.
		plus.forEach((section, nodes) -> new ArrayList<>(nodes.values()).forEach(node -> convert(section, node, "")));

		world.regions = regions;
		world.undergroundRegions = undergroundRegions;
		world.landmasses = landmasses;
		world.mountainPeaks = peaks;
		world.rivers = rivers;
		world.constructions = constructions;
		// The other files do not always list a kind that only one beast belongs to.
		Set<String> listed = creatures.stream().map(Creature::id).collect(Collectors.toSet());
		descriptions.forEach((id, words) -> {
			if (!listed.contains(id)) creatures.add(new Creature(id, "", "", Set.of(), words));
		});
		world.creatures = creatures;
		world.sites = sites;
		world.entities = entities;
		world.figures = figures;
		world.artifacts = artifacts;
		world.events = events;
		world.eventCollections = collections;
		world.eras = eras;
		world.writtenContents = writtenContents;
		world.currentYear = currentYear(prefix);
		Gaps.fill(world);
		Masquerade.hide(world, identities);
		return world.build();
	}

	/** The file names hold the date. If they were renamed, the last event is the best guess. */
	private int currentYear(String prefix) {
		Matcher date = DATE.matcher(prefix);
		if (date.find()) {
			return Integer.parseInt(date.group(1));
		}
		return events.stream().mapToInt(HistoricalEvent::year).max().orElse(0);
	}

	@Override
	public void rootValue(String name, String text) {
		if (name.equals("name")) {
			world.name = text;
		} else if (name.equals("altname")) {
			world.englishName = text;
		}
	}

	@Override
	public void record(String section, Node node) {
		if (readingPlus) {
			switch (section) {
				case "landmasses" -> landmasses.add(landmass(node));
				case "mountain_peaks" -> peaks.add(new MountainPeak(node.getInt("id"), node.get("name"),
					node.coord("coords"), node.getInt("height"), node.has("is_volcano")));
				case "rivers" -> rivers.add(river(node));
				case "creature_raw" -> creatures.add(creature(node));
				case "identities" -> identities.add(new Masquerade.Identity(node.getInt("id"), node.get("name"), node.getInt("histfig_id"), node.getInt("birth_year")));
				case "historical_event_relationships", "historical_event_relationship_supplements",
					"entity_populations", "poetic_forms", "musical_forms", "dance_forms" -> {
				}
				default -> plus.computeIfAbsent(section, key -> new LinkedHashMap<>()).put(node.getInt("id"), node);
			}
			return;
		}
		if (section.equals("historical_eras")) {
			eras.add(new Era(node.get("name"), node.getInt("start_year")));
			return;
		}
		Map<Integer, Node> others = plus.get(section);
		Node other = others == null ? null : others.remove(node.getInt("id"));
		String type = node.get("type");
		node.merge(other);
		convert(section, node, type);
	}

	/** {@code gameType} is the type from the game's own file, which can differ from the one in DFHack's. */
	private void convert(String section, Node node, String gameType) {
		switch (section) {
			case "regions" -> regions.add(new Region(node.getInt("id"), node.get("name"), gameType,
				node.get("evilness"), node.coords("coords")));
			case "underground_regions" -> undergroundRegions.add(new UndergroundRegion(node.getInt("id"), gameType,
				node.getInt("depth"), node.coords("coords")));
			case "world_constructions" -> constructions.add(new WorldConstruction(node.getInt("id"), node.get("name"),
				node.get("type"), node.coords("coords")));
			case "sites" -> site(node, gameType);
			case "entities" -> entities.add(entity(node));
			case "historical_figures" -> figures.add(figure(node, speechless()));
			case "artifacts" -> artifacts.add(artifact(node));
			case "historical_events" -> events.add(event(node, gameType));
			case "historical_event_collections" -> collections.add(collection(node));
			case "written_contents" -> writtenContents.add(writtenContent(node));
			default -> {
			}
		}
	}

	private static Landmass landmass(Node node) {
		return new Landmass(node.getInt("id"), node.get("name"), node.coord("coord_1"), node.coord("coord_2"));
	}

	private static River river(Node node) {
		List<River.Point> path = new ArrayList<>();
		for (String step : node.get("path").split("\\|")) {
			String[] parts = step.split(",");
			if (parts.length >= 5) {
				path.add(new River.Point(Fields.parseInt(parts[0]), Fields.parseInt(parts[1]), Fields.parseInt(parts[2]),
					Fields.parseInt(parts[3]), Fields.parseInt(parts[4])));
			}
		}
		// Unlike other positions, a river's end can be off the map, so -1 is a real value here.
		List<Coord> end = node.coords("end_pos");
		return new River(node.get("name"), List.copyOf(path), end.isEmpty() ? null : end.getFirst());
	}

	private Creature creature(Node node) {
		Set<String> flags = new HashSet<>();
		for (Node child : node.children()) {
			if (child.text().isEmpty()) {
				flags.add(child.name());
			}
		}
		return new Creature(node.get("creature_id"), node.get("name_singular"), node.get("name_plural"), Set.copyOf(flags),
			descriptions.getOrDefault(node.get("creature_id"), ""));
	}

	private void site(Node node, String type) {
		Coord coord = node.coord("coords");
		if (coord == null) {
			return;
		}
		sites.add(new Site(node.getInt("id"), type, node.get("name"), coord, bounds(node.get("rectangle")),
			node.getInt("civ_id"), node.getInt("cur_owner_id"), structures(node), node.fields()));
	}

	/** Reads "160,176:168,183". */
	private static Site.Bounds bounds(String text) {
		String[] parts = text.split("[,:]");
		if (parts.length != 4) {
			return null;
		}
		return new Site.Bounds(Fields.parseInt(parts[0]), Fields.parseInt(parts[1]), Fields.parseInt(parts[2]), Fields.parseInt(parts[3]));
	}

	/** After merging, a site can have two lists of structures. The game calls the id local_id and DFHack calls it id. */
	private static List<Structure> structures(Node site) {
		Map<Integer, Node> byId = new LinkedHashMap<>();
		for (Node list : site.children("structures")) {
			for (Node node : list.children("structure")) {
				int id = node.has("local_id") ? node.getInt("local_id") : node.getInt("id");
				Node known = byId.putIfAbsent(id, node);
				if (known != null) {
					known.merge(node);
				}
			}
		}
		List<Structure> structures = new ArrayList<>();
		byId.forEach((id, node) -> structures.add(new Structure(id, node.get("type").replace('_', ' '), node.get("name"),
			node.get("name2"), node.getInt("entity_id"),
			node.has("worship_hfid") ? node.getInt("worship_hfid") : node.getInt("deity"), node.ints("inhabitant"), node.fields())));
		return List.copyOf(structures);
	}

	private static Entity entity(Node node) {
		List<Entity.Link> links = new ArrayList<>();
		for (Node link : node.children("entity_link")) {
			links.add(new Entity.Link(link.get("type"), link.getInt("target"), link.getInt("strength")));
		}
		List<Entity.Position> positions = new ArrayList<>();
		for (Node position : node.children("entity_position")) {
			positions.add(new Entity.Position(position.getInt("id"), position.get("name"), position.get("name_male"), position.get("name_female")));
		}
		List<Entity.Assignment> assignments = new ArrayList<>();
		for (Node assignment : node.children("entity_position_assignment")) {
			assignments.add(new Entity.Assignment(assignment.getInt("id"), assignment.getInt("position_id"),
				assignment.getInt("histfig"), assignment.getInt("squad_id")));
		}
		// The highest position has the lowest number, but some exports name a diplomat before the king.
		assignments.sort(Comparator.comparingInt(Entity.Assignment::positionId));
		return new Entity(node.getInt("id"), node.get("name"), node.get("race").toUpperCase(Locale.ROOT), node.get("type"),
			List.copyOf(links), List.copyOf(positions), List.copyOf(assignments), node.ints("child"),
			node.ints("histfig_id"), node.ints("worship_id"), withOccasions(node));
	}

	/** The entity's own fields, and a line for each holiday it keeps. */
	private static Fields withOccasions(Node node) {
		Fields fields = node.fields();
		for (Node occasion : node.children(Occasion.FIELD)) {
			if (!occasion.has("name")) continue;
			fields = fields.with(Occasion.FIELD, Occasion.of(occasion.getInt("id"), occasion.get("name"),
				occasion.children("schedule").stream().filter(s -> s.has("type")).map(s -> s.get("type")).toList()).toString());
		}
		return fields;
	}

	/** The figure's own fields, and a line for each plot they are behind. An actor is only known by a number that this figure gave them. */
	private static Fields withPlots(Node node) {
		List<Node> plots = node.children(Intrigue.FIELD).stream().filter(plot -> !plot.children().isEmpty()).toList();
		if (plots.isEmpty()) return node.fields();
		Map<Integer, Integer> actors = new HashMap<>();
		for (Node actor : node.children("intrigue_actor")) actors.put(actor.getInt("local_id"), actor.getInt("hfid"));
		List<String> keys = new ArrayList<>(), values = new ArrayList<>();
		node.fields().forEach((key, value) -> {
			keys.add(key);
			values.add(value);
		});
		for (Node plot : plots) {
			keys.add(Intrigue.FIELD);
			values.add(new Intrigue(plot.get("type"), actors.getOrDefault(plot.getInt("actor_id"), -1), plot.getInt("artifact_id"),
				plot.getInt("entity_id"), plot.has("on_hold")).toString());
		}
		return new Fields(keys, values);
	}

	private Set<String> speechless() {
		if (speechless == null) {
			boolean known = creatures.stream().anyMatch(c -> c.flags().contains(SPEAKS));
			speechless = known ? creatures.stream().filter(c -> !c.flags().contains(SPEAKS)).map(Creature::id).collect(Collectors.toSet()) : Set.of();
		}
		return speechless;
	}

	private static HistoricalFigure figure(Node node, Set<String> speechless) {
		List<HistoricalFigure.EntityLink> entityLinks = new ArrayList<>();
		for (Node link : node.children("entity_link")) {
			entityLinks.add(new HistoricalFigure.EntityLink(link.get("link_type"), link.getInt("entity_id"), link.getInt("link_strength")));
		}
		List<HistoricalFigure.SiteLink> siteLinks = new ArrayList<>();
		for (Node link : node.children("site_link")) {
			siteLinks.add(new HistoricalFigure.SiteLink(link.get("link_type"), link.getInt("site_id"), link.getInt("sub_id"), link.getInt("entity_id")));
		}
		List<HistoricalFigure.FigureLink> figureLinks = new ArrayList<>();
		for (Node link : node.children("hf_link")) {
			figureLinks.add(new HistoricalFigure.FigureLink(link.get("link_type"), link.getInt("hfid"), link.getInt("link_strength")));
		}
		List<HistoricalFigure.Skill> skills = new ArrayList<>();
		for (Node skill : node.children("hf_skill")) {
			skills.add(new HistoricalFigure.Skill(skill.get("skill"), skill.getInt("total_ip")));
		}
		List<HistoricalFigure.Relationship> relationships = new ArrayList<>();
		for (Node relationship : node.children("vague_relationship")) {
			// The kind is an empty tag, such as <childhood_friend/>.
			for (Node kind : relationship.children()) {
				if (kind.text().isEmpty()) {
					relationships.add(new HistoricalFigure.Relationship(kind.name(), relationship.getInt("hfid")));
				}
			}
		}
		// Some peoples take in creatures that cannot speak, such as plump helmet men. Those live like anyone else.
		boolean wild = speechless.contains(node.get("race")) && entityLinks.stream().noneMatch(link -> link.type().equals("member"));
		Fields fields = wild ? withPlots(node).with(Beasts.WILD, "true") : withPlots(node);
		// The game's file is merged first, so its race, an id such as DWARF, comes before DFHack's "dwarf".
		return new HistoricalFigure(node.getInt("id"), node.get("name"), node.get("race"), node.get("caste"), node.getInt("sex"),
			node.getInt("birth_year"), node.getInt("death_year"), node.get("associated_type"), node.has("deity"), node.has("force"),
			node.texts("sphere"), List.copyOf(entityLinks), List.copyOf(siteLinks), List.copyOf(figureLinks), List.copyOf(skills),
			List.copyOf(relationships), node.ints("holds_artifact"), fields);
	}

	private static WrittenContent writtenContent(Node node) {
		List<WrittenContent.Reference> references = node.children("reference").stream()
			.map(r -> new WrittenContent.Reference(r.get("type").toUpperCase(Locale.ROOT), r.getInt("id"))).toList();
		// Both files list the styles, in words of their own. The game's come with a strength, as in "melancholy:2".
		List<String> named = node.texts("style"), graded = named.stream().filter(s -> s.contains(":")).toList();
		List<String> styles = (graded.isEmpty() ? named : graded).stream().map(s -> s.split(":")[0].replace('_', ' ').trim().toLowerCase(Locale.ROOT))
			.filter(s -> !s.isEmpty()).distinct().toList();
		// DFHack writes "ShortStory" where the game writes "short story".
		String form = firstOf(node.get("form"), node.get("type")).replaceAll("(\\p{Ll})(\\p{Lu})", "$1 $2").toLowerCase(Locale.ROOT);
		return new WrittenContent(node.getInt("id"), node.get("title"), form,
			node.has("author_hfid") ? node.getInt("author_hfid") : node.getInt("author"), styles, references);
	}

	private static Artifact artifact(Node node) {
		Node item = node.child("item");
		String name = firstOf(node.get("name"), item == null ? "" : described(item.get("name_string"), node.get("mat"), firstOf(node.get("item_subtype"), node.get("item_type"))));
		Set<Integer> writings = new LinkedHashSet<>(node.ints("writing"));
		if (item != null) {
			writings.addAll(item.ints("page_written_content_id"));
			writings.addAll(item.ints("writing_written_content_id"));
		}
		return new Artifact(node.getInt("id"), name, node.get("item_type"), node.get("item_subtype"), node.get("mat"),
			node.get("item_description"), node.getInt("site_id"), node.getInt("holder_hfid"), List.copyOf(writings), node.fields());
	}

	/** Without a name, the game only gives "primeval chaos scimitar", or for a mere piece of it "primeval chaos". */
	private static String described(String text, String material, String thing) {
		String known = text.replaceAll("[«»]", "").strip();
		if (material.isEmpty() || !known.startsWith(material)) {
			return known;
		}
		return "the " + (thing.isEmpty() ? "shard" : thing) + " of " + material;
	}

	private static HistoricalEvent event(Node node, String gameType) {
		List<String> types = node.texts("type");
		String plusType = gameType.isEmpty() ? node.get("type") : types.size() > 1 ? types.get(1) : "";
		return new HistoricalEvent(node.getInt("id"), gameType, plusType, node.getInt("year"), node.getInt("seconds72"), node.fields());
	}

	private static EventCollection collection(Node node) {
		Fields fields = node.fields();
		return new EventCollection(node.getInt("id"), node.get("type"), node.get("name"), node.getInt("start_year"),
			node.getInt("end_year"), fields.firstIntOf("aggressor_ent_id", "attacking_enid"),
			fields.firstIntOf("defender_ent_id", "defending_enid"), node.getInt("site_id"),
			fields.firstIntOf("parent_eventcol", "war_eventcol"), node.ints("event"), node.ints("eventcol"), fields);
	}

	private static String firstOf(String first, String second) {
		return first.isEmpty() ? second : first;
	}
}
