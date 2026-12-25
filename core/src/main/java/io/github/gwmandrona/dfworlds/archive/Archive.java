package io.github.gwmandrona.dfworlds.archive;

import io.github.gwmandrona.dfworlds.archive.Listing.Entry;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.Deed;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.util.*;

/**
 * The whole history of a world, sorted for looking things up. An event belongs to whatever its sentence names, so new kinds
 * of events are in here as soon as {@link Teller} can tell them, and nothing is that people would not tell.
 *
 * <p>Making one takes a moment in a large world. It never changes afterwards, so any thread can read it.
 */
public final class Archive {
	/** How many entries and events are sent at a time. */
	public static final int ENTRIES = 60, MOMENTS = 40;
	/** With more events than this, only those that mattered are listed at first. */
	private static final int MANY = 40;
	/** What counts as such, in {@link Teller#weight}. An age has room only for the greatest. */
	private static final int GREAT = 5, GREATEST = 8;
	private static final List<String> HERO_KEYS = List.of(Events.PLAYER, "helper", Events.WITH_ATTACKERS, Events.WITH_DEFENDERS, Legend.HERO);

	private record Titled(Entry entry, String searched) {
	}

	/** Every name in it is a link. */
	private final History history;
	private final DfWorld world;
	private final Teller teller;
	/** Everything that can be told, oldest first. */
	private final List<HistoricalEvent> events = new ArrayList<>();
	private final Map<Ref, List<HistoricalEvent>> about = new HashMap<>();
	private final Map<Ref, Integer> renown = new HashMap<>();
	/** The battles and wars that an event is part of, by its id. The smallest comes first. */
	private final Map<Integer, List<Ref>> wars = new HashMap<>();
	private final Map<String, Ref> heroes = new HashMap<>();
	private final Map<Shelf, List<Titled>> shelves = new EnumMap<>(Shelf.class);
	private final Dossier dossier;

	public Archive(History plain) {
		history = plain.linked();
		world = plain.world();
		teller = new Teller(history);
		for (HistoricalFigure figure : world.figures()) {
			String hero = figure.fields().get(Legend.HERO);
			if (hero != null) heroes.put(hero, new Ref(Ref.Kind.FIGURE, figure.id()));
		}
		sortWars();
		for (HistoricalEvent event : world.events().stream().sorted(History.ORDER).toList()) {
			String told = teller.tell(event).orElse("");
			if (told.isEmpty()) continue;
			events.add(event);
			int weight = Teller.weight(event);
			for (Ref ref : mentioned(event, told)) {
				about.computeIfAbsent(ref, k -> new ArrayList<>()).add(event);
				renown.merge(ref, weight, Integer::sum);
			}
		}
		dossier = new Dossier(this, history);
		fillShelves();
	}

	// --- Sorting -----------------------------------------------------------------------------------------------------

	private void sortWars() {
		for (EventCollection each : world.eventCollections()) {
			// What has no name of its own counts for the war or battle it is part of.
			Set<Integer> seen = new HashSet<>();
			for (EventCollection up = each; up != null && seen.add(up.id()); up = world.eventCollection(up.parentId())) {
				if (isNamed(up)) add(each.eventIds(), new Ref(Ref.Kind.WAR, up.id()));
			}
		}
		List<EventCollection> all = world.eventCollections().stream().filter(c -> c.type().equals("war")).toList();
		// The attacks of a war that goes on after the export are not listed with it.
		for (HistoricalEvent event : world.events()) {
			if (wars.containsKey(event.id())) continue;
			int attacker = civilization(event, "attacker_civ_id", "source"), defender = civilization(event, "defender_civ_id", "destination");
			if (attacker < 0 || defender < 0) continue;
			all.stream().filter(w -> w.startYear() <= event.year() && (w.endYear() < 0 || w.endYear() >= event.year()))
				.filter(w -> w.aggressorId() == attacker && w.defenderId() == defender || w.aggressorId() == defender && w.defenderId() == attacker)
				.max(Comparator.comparingInt(EventCollection::startYear)).ifPresent(w -> add(List.of(event.id()), new Ref(Ref.Kind.WAR, w.id())));
		}
	}

	private void add(List<Integer> eventIds, Ref war) {
		for (int id : eventIds) {
			List<Ref> all = wars.computeIfAbsent(id, k -> new ArrayList<>(2));
			if (!all.contains(war)) all.add(war);
		}
	}

	private int civilization(HistoricalEvent event, String... keys) {
		int group = History.id(event, keys);
		Entity civilization = WorldLookup.civilizationOf(world, world.entity(group));
		return civilization == null ? group : civilization.id();
	}

	static boolean isNamed(EventCollection collection) {
		return (collection.type().equals("war") || collection.type().equals("battle")) && collection.name() != null && !collection.name().isBlank();
	}

	private Set<Ref> mentioned(HistoricalEvent event, String told) {
		Set<Ref> refs = new LinkedHashSet<>();
		Ref.parse(told).forEach(span -> {
			if (span.to() != null) refs.add(span.to());
		});
		refs.addAll(wars.getOrDefault(event.id(), List.of()));
		if (!heroes.isEmpty()) {
			for (String key : HERO_KEYS) {
				if (event.fields().has(key)) Legend.names(event, key).stream().map(heroes::get).filter(Objects::nonNull).forEach(refs::add);
			}
		}
		return refs;
	}

	private void fillShelves() {
		Map<Shelf, List<Entry>> all = new EnumMap<>(Shelf.class);
		for (Shelf shelf : Shelf.values()) all.put(shelf, new ArrayList<>());
		for (HistoricalFigure figure : world.figures()) {
			Shelf shelf = figure.deity() || figure.force() ? Shelf.GODS : Beasts.isBeast(figure) || Beasts.isGuardian(figure) ? Shelf.BEASTS : Shelf.PEOPLE;
			put(all.get(shelf), Ref.Kind.FIGURE, figure.id(), figure.name(), dossier.kind(figure, false));
		}
		for (Site site : world.sites()) {
			put(all.get(Shelf.PLACES), Ref.Kind.SITE, site.id(), site.name(),
				site.type().toLowerCase(Locale.ROOT) + (SiteFate.of(history, site).kind().ruined() ? ", in ruins" : ""));
		}
		for (Entity group : world.entities()) put(all.get(Shelf.GROUPS), Ref.Kind.GROUP, group.id(), group.name(), Dossier.kind(group));
		for (EventCollection war : world.eventCollections()) {
			if (isNamed(war)) put(all.get(Shelf.WARS), Ref.Kind.WAR, war.id(), war.name(), war.type() + ", " + Dossier.years(war));
		}
		for (Artifact artifact : world.artifacts()) put(all.get(Shelf.ARTIFACTS), Ref.Kind.ARTIFACT, artifact.id(), artifact.name(), Dossier.kind(artifact));
		for (WrittenContent work : world.writtenContents()) {
			put(all.get(Shelf.WRITINGS), Ref.Kind.WRITING, work.id(), work.title(),
				work.type() + (world.figure(work.authorId()) == null ? "" : " by " + Ref.plain(history.figureName(work.authorId()))));
		}
		for (int i = 0; i < world.eras().size(); i++) put(all.get(Shelf.AGES), Ref.Kind.AGE, i, world.eras().get(i).name(), dossier.yearsOf(i));
		all.forEach((shelf, entries) -> {
			if (shelf != Shelf.AGES) {
				entries.sort(Comparator.comparing((Entry e) -> !isGreatPeople(e.ref())).thenComparing(e -> -renown(e.ref())).thenComparing(Entry::name));
			}
			shelves.put(shelf, entries.stream().map(e -> new Titled(e, simple(e.name() + " " + e.detail()))).toList());
		});
	}

	private static void put(List<Entry> to, Ref.Kind kind, int id, String name, String detail) {
		if (name != null && !name.isBlank()) to.add(new Entry(new Ref(kind, id), Names.title(name), detail));
	}

	/** Civilizations that did something come before the many governments of their towns. */
	private boolean isGreatPeople(Ref ref) {
		return ref.kind() == Ref.Kind.GROUP && world.entity(ref.id()).type().equals("civilization") && about.containsKey(ref);
	}

	/** Small letters without accents, so that "Amuk" finds "Amûk". */
	private static String simple(String text) {
		return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
	}

	// --- Reading -----------------------------------------------------------------------------------------------------

	int renown(Ref ref) { return renown.getOrDefault(ref, 0); }

	List<HistoricalEvent> about(Ref ref) { return about.getOrDefault(ref, List.of()); }

	/** Someone who only knows part of history: whatever the events they know of mention, and what they know besides. */
	public Reader reader(Set<Ref> known, Collection<Integer> knownEvents, List<Deed> unwritten) {
		Set<Ref> all = new HashSet<>(known);
		Set<Integer> ids = new HashSet<>();
		for (int id : knownEvents) {
			HistoricalEvent event = world.event(id);
			String told = event == null ? "" : teller.tell(event).orElse("");
			if (told.isEmpty()) continue;
			ids.add(id);
			all.addAll(mentioned(event, told));
		}
		for (Deed deed : unwritten) Ref.parse(deed.tell(history)).stream().map(Ref.Span::to).filter(Objects::nonNull).forEach(all::add);
		return new Reader(false, all, ids, unwritten);
	}

	/** What stands on a shelf and has every word of the query in its name or description. */
	public Listing list(Shelf shelf, String query, int offset, Reader reader) {
		String wanted = simple(query).trim();
		String[] words = wanted.isEmpty() ? new String[0] : wanted.split("\\s+");
		List<Titled> found = new ArrayList<>(shelves.get(shelf).stream().filter(t -> reader.knows(t.entry().ref()))
			.filter(t -> Arrays.stream(words).allMatch(t.searched()::contains)).toList());
		// Whoever is called that comes before whoever only has it in their description.
		if (words.length > 0) found.sort(Comparator.comparing((Titled t) -> !t.searched().startsWith(wanted)).thenComparing(t -> !simple(t.entry().name()).contains(wanted)));
		int from = Math.clamp(offset, 0, found.size());
		return new Listing(shelf, query, from, found.size(), found.subList(from, Math.min(found.size(), from + ENTRIES)).stream().map(t -> current(t.entry(), reader)).toList());
	}

	private Entry current(Entry entry, Reader reader) {
		HistoricalFigure figure = entry.ref().kind() == Ref.Kind.FIGURE ? world.figure(entry.ref().id()) : null;
		return figure == null || !reader.buried(figure.id()) ? entry : new Entry(entry.ref(), entry.name(), dossier.kind(figure, true));
	}

	/** @param everything true for every event, and false for those that mattered if there are many */
	public Leaf read(Ref ref, int offset, boolean everything, Reader reader) {
		String name = nameOf(ref);
		if (name.isEmpty() || !reader.knows(ref)) return Leaf.unknown(ref);
		List<HistoricalEvent> all = (ref.kind() == Ref.Kind.AGE ? dossier.during(ref.id(), events) : about(ref)).stream().filter(e -> reader.knowsEvent(e.id())).toList();
		int least = ref.kind() == Ref.Kind.AGE ? GREATEST : GREAT;
		boolean great = !everything && all.size() > MANY;
		List<HistoricalEvent> listed = !great ? all : all.stream().filter(e -> Teller.weight(e) >= least || isEndOf(ref, e)).toList();
		List<Leaf.Moment> late = reader.unwritten().stream().filter(d -> ref.kind() != Ref.Kind.AGE || ref.id() == world.eras().size() - 1)
			.map(d -> new Leaf.Moment(d.year(), sentence(d.year(), d.tell(history)))).filter(m -> ref.kind() == Ref.Kind.AGE || mentions(m.text(), ref)).toList();
		int total = listed.size() + late.size(), from = Math.clamp(offset, 0, total);
		List<Leaf.Moment> moments = new ArrayList<>();
		for (int i = from; i < Math.min(total, from + MOMENTS); i++) {
			moments.add(i < listed.size() ? moment(listed.get(i), ref) : late.get(i - listed.size()));
		}
		return new Leaf(ref, name, dossier.describe(ref, reader), dossier.facts(ref, reader), great, all.size() + late.size(), total, from, moments);
	}

	private static boolean isEndOf(Ref ref, HistoricalEvent event) {
		return ref.kind() == Ref.Kind.FIGURE && event.isType("hf died") && History.id(event, "hfid", "victim_hf") == ref.id();
	}

	private static boolean mentions(String marked, Ref ref) { return Ref.parse(marked).stream().anyMatch(span -> ref.equals(span.to())); }

	private Leaf.Moment moment(HistoricalEvent event, Ref on) {
		String text = sentence(event.year(), teller.tell(event).orElseThrow());
		Ref battle = wars.getOrDefault(event.id(), List.of()).stream().filter(w -> world.eventCollection(w.id()).type().equals("battle")).findFirst().orElse(null);
		if (battle != null && !battle.equals(on)) text = text.substring(0, text.length() - 1) + " during " + mark(battle) + ".";
		return new Leaf.Moment(event.year(), text);
	}

	/** Without the year, which stands beside it. */
	private static String sentence(int year, String told) {
		String start = "In the year " + year + ", ";
		return Ref.capital(told.startsWith(start) ? told.substring(start.length()) : told);
	}

	/** Its name as a link in the middle of a sentence. */
	String mark(Ref ref) {
		String raw = rawName(ref);
		return ref.mark(ref.kind() == Ref.Kind.WRITING ? Names.title(raw) : Names.within(raw));
	}

	private String nameOf(Ref ref) { return Names.title(rawName(ref)); }

	private String rawName(Ref ref) {
		String name = switch (ref.kind()) {
			case FIGURE -> history.figure(ref.id()).map(HistoricalFigure::name).orElse("");
			case SITE -> history.site(ref.id()).map(Site::name).orElse("");
			case GROUP -> history.entity(ref.id()).map(Entity::name).orElse("");
			case WAR -> Optional.ofNullable(world.eventCollection(ref.id())).filter(Archive::isNamed).map(EventCollection::name).orElse("");
			case ARTIFACT -> history.artifact(ref.id()).map(Artifact::name).orElse("");
			case WRITING -> Optional.ofNullable(world.writtenContent(ref.id())).map(WrittenContent::title).orElse("");
			case AGE -> ref.id() >= 0 && ref.id() < world.eras().size() ? world.eras().get(ref.id()).name() : "";
		};
		return name == null ? "" : name;
	}
}
