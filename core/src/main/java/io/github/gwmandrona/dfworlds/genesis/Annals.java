package io.github.gwmandrona.dfworlds.genesis;

import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.season.Occasion;
import java.util.*;

/**
 * Everybody and everything of a new world while it is written down. Numbers are given out in order, and what belongs together
 * is entered on both sides, as it is in an exported world.
 */
final class Annals {
	static final class Person {
		int id, sex, birth, death = -1;
		/** When old age takes them, if nothing else does before. */
		int last = Integer.MAX_VALUE;
		/** Where they live while history runs, or null. */
		Place home;
		String name, race, caste, job = "standard";
		boolean deity, force;
		List<String> spheres = List.of();
		final List<HistoricalFigure.EntityLink> groups = new ArrayList<>();
		final List<HistoricalFigure.SiteLink> places = new ArrayList<>();
		final List<HistoricalFigure.FigureLink> kin = new ArrayList<>();
		final List<HistoricalFigure.Skill> skills = new ArrayList<>();
		final List<HistoricalFigure.Relationship> feelings = new ArrayList<>();
		final List<Integer> holds = new ArrayList<>();
		final List<String> fields = new ArrayList<>();

		boolean isAlive() { return death == -1; }

		private HistoricalFigure build() {
			return new HistoricalFigure(id, name, race, caste, sex, birth, death, job, deity, force, spheres, List.copyOf(groups), List.copyOf(places), List.copyOf(kin),
				List.copyOf(skills), List.copyOf(feelings), List.copyOf(holds), fieldsOf(fields));
		}
	}

	static final class Group {
		int id, parent = -1;
		String name, race, type;
		final List<Integer> children = new ArrayList<>();
		final Set<Integer> members = new LinkedHashSet<>();
		final List<Integer> worship = new ArrayList<>();
		final List<Entity.Position> offices = new ArrayList<>();
		final List<Entity.Assignment> holders = new ArrayList<>();
		final List<String> fields = new ArrayList<>();
		/** What each of its holidays is held for: the holiday, and the event. */
		final Map<Integer, Integer> origins = new LinkedHashMap<>();

		private Entity build() {
			List<Entity.Link> links = new ArrayList<>();
			if (parent >= 0) links.add(new Entity.Link("PARENT", parent, 100));
			children.forEach(c -> links.add(new Entity.Link("CHILD", c, 100)));
			return new Entity(id, name, race, type, List.copyOf(links), List.copyOf(offices), List.copyOf(holders), List.copyOf(children), List.copyOf(members), List.copyOf(worship), fieldsOf(fields));
		}
	}

	static final class Place {
		int id, tile, civ = -1, owner = -1, founded, folk;
		String type, name;
		/** Those who run it, or used to. */
		Group council;
		/** Whoever leads it while history runs, or null. */
		Person leader;
		Coord at;
		final List<Structure> buildings = new ArrayList<>();
		final List<Person> people = new ArrayList<>();

		private Site build(int size) {
			int left = at.x() * 16 + (16 - size) / 2, top = at.y() * 16 + (16 - size) / 2;
			return new Site(id, type, name, at, new Site.Bounds(left, top, left + size - 1, top + size - 1), civ, owner, List.copyOf(buildings), Fields.EMPTY);
		}
	}

	/** How many sixteenths of a tile each kind of place takes up. */
	private static final Map<String, Integer> SIZES = Map.ofEntries(Map.entry("town", 12), Map.entry("fortress", 5), Map.entry("mountain halls", 4), Map.entry("hillocks", 3),
		Map.entry("hamlet", 4), Map.entry("forest retreat", 6), Map.entry("dark fortress", 10), Map.entry("dark pits", 3), Map.entry("tower", 2), Map.entry("camp", 2), Map.entry("monastery", 3));

	/** What was noted of an event before all of them are put in order. */
	private record Note(int year, int time, int order, String type, Fields fields) {
	}

	/** What was noted of a war, a battle or a raid. Its events are named by the order in which they were noted. */
	private static final class Affair {
		final int id, start, aggressor, defender, site, parent;
		final String type, name;
		final List<Integer> notes, parts = new ArrayList<>();
		final Fields fields;
		int end;

		Affair(int id, String type, String name, int start, int end, int aggressor, int defender, int site, int parent, List<Integer> notes, Fields fields) {
			this.id = id;
			this.type = type;
			this.name = name;
			this.start = start;
			this.end = end;
			this.aggressor = aggressor;
			this.defender = defender;
			this.site = site;
			this.parent = parent;
			this.notes = notes;
			this.fields = fields;
		}
	}

	/** On a text: it is about something that was noted, by the number that {@link #note} gave back. */
	static final String NOTE = "NOTE";
	private static final int YEAR = 403_200;

	private final Random dice;
	final List<Person> people = new ArrayList<>();
	final List<Group> groups = new ArrayList<>();
	final List<Place> places = new ArrayList<>();
	final List<Artifact> treasures = new ArrayList<>();
	final List<WrittenContent> writings = new ArrayList<>();
	final List<WorldConstruction> roads = new ArrayList<>();
	private final List<Note> notes = new ArrayList<>();
	private final List<Affair> affairs = new ArrayList<>();

	/** The year that is being told right now, in the order in which things happen, and how far into it. */
	private int now = Integer.MIN_VALUE, clock;

	Annals(Random dice) { this.dice = dice; }

	/** From now on, what is noted for this year follows what was noted before. */
	void turn(int year) {
		now = year;
		clock = 0;
	}

	private int time(int year) {
		if (year != now) return dice.nextInt(YEAR);
		// However much happens, there is always a little of the year left.
		clock += 1 + dice.nextInt(Math.max(1, (YEAR - clock) / 30));
		return Math.min(YEAR - 1, clock);
	}

	static Fields fieldsOf(List<String> pairs) {
		List<String> keys = new ArrayList<>(), values = new ArrayList<>();
		for (int i = 0; i < pairs.size(); i += 2) {
			keys.add(pairs.get(i));
			values.add(pairs.get(i + 1));
		}
		return keys.isEmpty() ? Fields.EMPTY : new Fields(keys, values);
	}

	Person person(String name, String race, int birth) {
		Person person = new Person();
		person.id = people.size();
		person.name = name;
		person.race = race;
		person.sex = dice.nextInt(2);
		person.caste = person.sex == HistoricalFigure.MALE ? "MALE" : "FEMALE";
		person.birth = birth;
		people.add(person);
		return person;
	}

	/** Someone who is neither a man nor a woman, and older than history. */
	Person being(String name, String race, String... spheres) {
		Person being = person(name, race, -1);
		being.sex = -1;
		being.caste = "DEFAULT";
		being.spheres = List.of(spheres);
		return being;
	}

	Group group(String name, String race, String type, Group parent) {
		Group group = new Group();
		group.id = groups.size();
		group.name = name;
		group.race = race;
		group.type = type;
		groups.add(group);
		if (parent != null) {
			group.parent = parent.id;
			parent.children.add(group.id);
		}
		return group;
	}

	Place place(String type, String name, int tile, Coord at, int civ, int founded) {
		Place place = new Place();
		place.id = places.size() + 1;
		place.type = type;
		place.name = name;
		place.tile = tile;
		place.at = at;
		place.civ = civ;
		place.founded = founded;
		places.add(place);
		return place;
	}

	void join(Person person, Group group, boolean former) {
		person.groups.add(new HistoricalFigure.EntityLink(former ? "former member" : "member", group.id, 100));
		if (!former) group.members.add(person.id);
	}

	/** @param woman what a woman is called in this office, or the same */
	int appoint(Person person, Group group, String man, String woman, int year, Object... more) {
		int office = -1;
		for (Entity.Position p : group.offices) if (p.name().equals(man) || p.nameMale().equals(man)) office = p.id();
		if (office < 0) {
			office = group.offices.size();
			group.offices.add(man.equals(woman) ? new Entity.Position(office, man, "", "") : new Entity.Position(office, "", man, woman));
		}
		int id = office;
		group.holders.removeIf(h -> h.positionId() == id);
		if (person.isAlive()) group.holders.add(new Entity.Assignment(group.holders.size(), office, person.id, -1));
		if (person.isAlive() && !group.members.contains(person.id)) join(person, group, false);
		List<Object> facts = new ArrayList<>(List.of("civ_id", group.id, "hfid", person.id, "link", "position", "position", person.sex == HistoricalFigure.FEMALE ? woman : man, "position_id", office));
		facts.addAll(List.of(more));
		return note(year, "add hf entity link", facts.toArray());
	}

	void link(Person one, String is, Person other, int strength) { one.kin.add(new HistoricalFigure.FigureLink(is, other.id, strength)); }

	void feel(Person one, Person other, String type) {
		one.feelings.add(new HistoricalFigure.Relationship(type, other.id));
		other.feelings.add(new HistoricalFigure.Relationship(type, one.id));
	}

	void settle(Person person, Place place, String link, int building, int year) {
		person.places.add(new HistoricalFigure.SiteLink(link, place.id, building, -1));
		place.people.add(person);
		note(year, "change hf state", "hfid", person.id, "state", "settled", "reason", "none", "site_id", place.id, "subregion_id", -1, "feature_layer_id", -1, "coords", place.at.x() + "," + place.at.y());
	}

	int note(int year, String type, Object... fields) {
		List<String> pairs = Arrays.stream(fields).map(String::valueOf).toList();
		notes.add(new Note(year, time(year), notes.size(), type, fieldsOf(pairs)));
		return notes.size() - 1;
	}

	/** What {@link #note} gave back last. */
	int lastNote() { return notes.size() - 1; }

	/** @param killer null if it was old age @param weapon an artifact, or -1 */
	int die(Person dead, Person killer, Place where, int year, String cause, int weapon, Object... more) {
		dead.death = year;
		List<Object> facts = new ArrayList<>(List.of("hfid", dead.id, "slayer_hfid", killer == null ? -1 : killer.id, "slayer_race", killer == null ? "" : killer.race, "slayer_caste", killer == null ? "" : killer.caste,
			"slayer_item_id", weapon, "slayer_shooter_item_id", -1, "cause", cause, "site_id", where == null ? -1 : where.id, "subregion_id", -1, "feature_layer_id", -1));
		facts.addAll(List.of(more));
		return note(year, "hf died", facts.toArray());
	}

	/** @param events what {@link #note} gave back for them @param parent a war, or -1 @return its number */
	int affair(String type, String name, int start, int end, int aggressor, int defender, int site, int parent, List<Integer> events, Object... fields) {
		Affair affair = new Affair(affairs.size(), type, name, start, end, aggressor, defender, site, parent, new ArrayList<>(events), fieldsOf(Arrays.stream(fields).map(String::valueOf).toList()));
		affairs.add(affair);
		if (parent >= 0) affairs.get(parent).parts.add(affair.id);
		return affair.id;
	}

	void end(int affair, int year) { affairs.get(affair).end = year; }

	void add(int affair, int event) { affairs.get(affair).notes.add(event); }

	Artifact treasure(String name, String type, String subtype, String material, String description, Place site, Person holder, Person maker, Place madeAt, int year, WrittenContent text, Object... more) {
		Artifact made = new Artifact(treasures.size(), name, type, subtype, material, description, site == null ? -1 : site.id, holder == null ? -1 : holder.id, text == null ? List.of() : List.of(text.id()), Fields.EMPTY);
		treasures.add(made);
		if (holder != null) holder.holds.add(made.id());
		List<Object> facts = new ArrayList<>(List.of("artifact_id", made.id(), "unit_id", -1, "hist_figure_id", maker.id, "site_id", madeAt.id));
		facts.addAll(List.of(more));
		note(year, "artifact created", facts.toArray());
		return made;
	}

	/** Notes down who has a treasure from now on. Without a place and a person, nobody does. */
	void give(int treasure, Place place, Person holder) {
		Artifact old = treasures.get(treasure);
		if (old.holderId() >= 0) people.get(old.holderId()).holds.remove((Integer) treasure);
		if (holder != null) holder.holds.add(treasure);
		treasures.set(treasure, new Artifact(old.id(), old.name(), old.itemType(), old.itemSubtype(), old.material(), old.description(), place == null ? -1 : place.id, holder == null ? -1 : holder.id, old.writingIds(), old.fields()));
	}

	/** Moves a town government from one people to another. */
	void join(Group council, Group people) {
		groups.get(council.parent).children.remove((Integer) council.id);
		council.parent = people.id;
		people.children.add(council.id);
	}

	/** The dead belong to nothing any more, and hold no office. */
	private void bury() {
		for (Group group : groups) {
			group.members.removeIf(m -> !people.get(m).isAlive());
			group.holders.removeIf(h -> !people.get(h.figureId()).isAlive());
		}
		for (Person person : people) {
			if (person.isAlive()) continue;
			Set<Integer> known = new HashSet<>();
			List<HistoricalFigure.EntityLink> groups = person.groups.stream().filter(g -> known.add(g.entityId())).map(g -> new HistoricalFigure.EntityLink("former member", g.entityId(), g.strength())).toList();
			person.groups.clear();
			person.groups.addAll(groups);
		}
	}

	/** Puts everything into the form that the rest of the mod reads. Events are numbered in the order in which they happened. */
	void into(DfWorld.Builder world) {
		bury();
		List<Note> order = new ArrayList<>(notes);
		order.sort(Comparator.comparingInt(Note::year).thenComparingInt(Note::time).thenComparingInt(Note::order));
		int[] numbers = new int[notes.size()];
		List<HistoricalEvent> events = new ArrayList<>();
		for (Note note : order) {
			numbers[note.order] = events.size();
			events.add(new HistoricalEvent(events.size(), note.type, "", note.year, note.time, note.fields));
		}
		world.events = events;
		world.eventCollections = affairs.stream().map(a -> new EventCollection(a.id, a.type, a.name, a.start, a.end, a.aggressor, a.defender, a.site, a.parent,
			a.notes.stream().map(n -> numbers[n]).sorted().toList(), List.copyOf(a.parts), a.fields)).toList();
		for (Group group : groups) group.origins.forEach((holiday, note) -> group.fields.addAll(List.of(Occasion.ORIGIN, holiday + "|" + numbers[note])));
		world.figures = people.stream().map(Person::build).toList();
		world.entities = groups.stream().map(Group::build).toList();
		world.sites = places.stream().map(p -> p.build(SIZES.getOrDefault(p.type, 1))).toList();
		world.artifacts = List.copyOf(treasures);
		world.writtenContents = writings.stream().map(w -> new WrittenContent(w.id(), w.title(), w.type(), w.authorId(), w.styles(),
			w.references().stream().map(r -> r.type().equals(NOTE) ? new WrittenContent.Reference("HISTORICAL_EVENT", numbers[r.id()]) : r).toList())).toList();
		world.constructions = List.copyOf(roads);
	}
}
