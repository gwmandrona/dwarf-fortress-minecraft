package io.github.gwmandrona.dfworlds.living;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.society.Lineage;
import io.github.gwmandrona.dfworlds.society.Regard;
import io.github.gwmandrona.dfworlds.society.Tie;
import io.github.gwmandrona.dfworlds.society.Ties;
import io.github.gwmandrona.dfworlds.story.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Children who grow up, and what they take over. */
class FamiliesTest {
	private static final int PARENT = 9001, CHILD = 9002, OTHER = 9003;
	private static DfWorld sample;
	private static Entity realm;
	private static HistoricalFigure ruler;
	private static Site town;

	@BeforeAll
	static void load(@TempDir Path empty) {
		sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
		realm = sample.entities().stream().filter(e -> e.type().equals("civilization") && e.race().equals("DWARF")).findFirst().orElseThrow();
		ruler = sample.figure(realm.assignments().getFirst().figureId());
		town = new History(sample).homeOf(ruler).orElseThrow();
	}

	private static HistoricalFigure person(int id, String name, int age, String job, List<HistoricalFigure.FigureLink> family, List<HistoricalFigure.Skill> skills,
			List<HistoricalFigure.Relationship> feelings) {
		return new HistoricalFigure(id, name, "DWARF", "MALE", HistoricalFigure.MALE, sample.currentYear() - age, -1, job, false, false, List.of(),
			List.of(new HistoricalFigure.EntityLink("member", realm.id(), 100)), List.of(new HistoricalFigure.SiteLink("home site building", town.id(), -1, -1)),
			family, skills, feelings, List.of(), Fields.EMPTY);
	}

	private static HistoricalFigure child(int id, String name, int age, String job, int father) {
		return person(id, name, age, job, List.of(new HistoricalFigure.FigureLink("father", father, 100)), List.of(), List.of());
	}

	private static List<HistoricalFigure.FigureLink> children(int... ids) {
		return Arrays.stream(ids).mapToObj(id -> new HistoricalFigure.FigureLink("child", id, 100)).toList();
	}

	/** The sample with more people in it, or others instead of those with the same id. */
	private static DfWorld with(HistoricalFigure... people) {
		Map<Integer, HistoricalFigure> all = new LinkedHashMap<>();
		sample.figures().forEach(f -> all.put(f.id(), f));
		for (HistoricalFigure person : people) all.put(person.id(), person);
		DfWorld.Builder w = new DfWorld.Builder();
		w.name = sample.name();
		w.width = sample.width();
		w.height = sample.height();
		w.currentYear = sample.currentYear();
		w.tiles = sample.tiles();
		w.sites = List.copyOf(sample.sites());
		w.entities = List.copyOf(sample.entities());
		w.figures = List.copyOf(all.values());
		w.artifacts = List.copyOf(sample.artifacts());
		w.events = List.copyOf(sample.events());
		w.eventCollections = List.copyOf(sample.eventCollections());
		return w.build();
	}

	private static Shield caring(int... figures) {
		Set<Integer> all = new HashSet<>();
		for (int figure : figures) all.add(figure);
		return new Shield(Set.of(town.id()), all, Set.of());
	}

	private static Deed slew(int figure) { return new Deed(Deed.Kind.SLEW, figure, town.id(), sample.currentYear(), "Alex"); }

	private static Optional<HistoricalEvent> find(List<HistoricalEvent> events, String type, int figure) {
		return events.stream().filter(e -> e.isType(type) && e.fields().getInt("hfid") == figure).findFirst();
	}

	private static String told(Chronicler chronicler, HistoricalEvent event) { return new Teller(chronicler.history()).tell(event).orElseThrow(); }

	@Test
	void theRegentGivesWayToTheHeirWhoRemembersWhoKilledThem() {
		// Whatever family the ruler had is left out of this.
		HistoricalFigure alone = new HistoricalFigure(ruler.id(), ruler.name(), ruler.race(), "MALE", HistoricalFigure.MALE, ruler.birthYear(), -1, ruler.associatedType(), false, false,
			List.of(), ruler.entityLinks(), ruler.siteLinks(), children(CHILD), List.of(), List.of(), List.of(), ruler.fields());
		DfWorld world = with(alone, child(CHILD, "urist lamplight", 10, "child", ruler.id()));
		// In a few of a hundred worlds, 3 and 4 among them, a war takes the throne from the child.
		Chronicler chronicler = new Chronicler(world, List.of(), 5);
		Shield caring = caring(CHILD);
		List<HistoricalEvent> log = new ArrayList<>(chronicler.pass(caring, List.of(slew(ruler.id()))));
		HistoricalEvent stopgap = log.stream().filter(e -> e.isType(Events.APPOINTED) && e.fields().getInt("civ_id") == realm.id()).findFirst().orElseThrow();
		assertEquals(CHILD, stopgap.fields().getInt(Events.REGENT_FOR), stopgap.toString());
		assertTrue(told(chronicler, stopgap).contains("Urist Lamplight"), told(chronicler, stopgap));
		HistoricalFigure regent = chronicler.history().world().figure(stopgap.fields().getInt("hfid"));
		assertEquals("I only rule until Urist Lamplight is old enough.", Lineage.calling(chronicler.history(), regent));

		Set<Integer> slain = Set.of(ruler.id());
		HistoricalFigure heir = chronicler.history().world().figure(CHILD);
		Regard regard = Lineage.upbringing(chronicler.history().world(), heir, slain, id -> 0);
		assertEquals(Regard.Rank.HATED, regard.rank());

		// The game is saved and loaded while the child grows.
		for (int season = 0; season < 16; season++) log.addAll(chronicler.pass(caring, List.of()));
		chronicler = new Chronicler(world, log, 5);
		for (int season = 0; season < 20; season++) log.addAll(chronicler.pass(caring, List.of()));
		HistoricalEvent crowned = find(log, Events.APPOINTED, CHILD).orElseThrow();
		assertEquals(sample.currentYear() + 8, crowned.year());
		assertEquals(ruler.id(), crowned.fields().getInt(Events.HEIR_OF));
		assertTrue(find(log, Events.GREW_UP, CHILD).isPresent());
		assertEquals(CHILD, chronicler.history().world().entity(realm.id()).assignments().getFirst().figureId());
		String said = Lineage.accusation(chronicler.history(), chronicler.history().world().figure(CHILD), regard, slain).orElseThrow();
		assertEquals("You killed my father, " + Names.within(ruler.name()) + ". I was 10 years old. Now I sit where they sat, and I have not forgotten.", said);
	}

	@Test
	void aChildGoesOnWithTheSmithy() {
		HistoricalFigure smith = person(PARENT, "domas ironhand", 60, "blacksmith", children(CHILD, OTHER), List.of(new HistoricalFigure.Skill("FORGE_WEAPON", 9000),
			new HistoricalFigure.Skill("AXE", 9000)), List.of());
		DfWorld world = with(smith, child(CHILD, "ast ironhand", 25, "standard", PARENT), child(OTHER, "zon ironhand", 16, "child", PARENT));
		Chronicler chronicler = new Chronicler(world, List.of(), 3);
		// Those a player promised something about change nothing in their lives, so nobody is cared for in the first season.
		List<HistoricalEvent> log = new ArrayList<>(chronicler.pass(caring(), List.of(slew(PARENT))));
		HistoricalEvent handed = find(log, Events.HANDED_ON, CHILD).orElseThrow();
		assertTrue(told(chronicler, handed).contains("Ast Ironhand"), told(chronicler, handed));
		HistoricalFigure heir = chronicler.history().world().figure(CHILD);
		assertEquals("blacksmith", heir.associatedType());
		assertEquals(List.of(new HistoricalFigure.Skill("FORGE_WEAPON", 9000)), heir.skills(), "They fight as well as their parent, or work worse");
		assertEquals("I do the work of my father, Domas Ironhand, now.", Lineage.calling(chronicler.history(), heir));

		for (int season = 0; season < 12; season++) log.addAll(chronicler.pass(caring(OTHER), List.of()));
		HistoricalEvent grown = find(log, Events.GREW_UP, OTHER).orElseThrow();
		assertEquals(sample.currentYear() + 2, grown.year());
		assertEquals("blacksmith", grown.fields().get("job"), "Nobody followed the dead smith");
		assertTrue(told(chronicler, grown).contains("Zon Ironhand"), told(chronicler, grown));
	}

	@Test
	void theOldHandOnTheirWorkAndRest() {
		DfWorld world = with(person(PARENT, "domas ironhand", 100, "mason", children(CHILD), List.of(), List.of()), child(CHILD, "ast ironhand", 30, "standard", PARENT));
		Chronicler chronicler = new Chronicler(world, List.of(), 3);
		List<HistoricalEvent> log = new ArrayList<>();
		for (int season = 0; season < 160 && find(log, Events.HANDED_ON, CHILD).isEmpty(); season++) log.addAll(chronicler.pass(caring(), List.of()));
		HistoricalEvent handed = find(log, Events.HANDED_ON, CHILD).orElseThrow();
		assertEquals("false", handed.fields().get("died"), "They worked until they died");
		HistoricalFigure old = chronicler.history().world().figure(PARENT);
		assertEquals(Families.ELDER, old.associatedType());
		assertTrue(Lineage.calling(chronicler.history(), old).contains("does my work now"), Lineage.calling(chronicler.history(), old));
	}

	@Test
	void quarrelsOutliveThoseWhoBeganThem() {
		int feuds = 0;
		for (long seed = 1; seed <= 12; seed++) {
			DfWorld world = with(person(PARENT, "domas ironhand", 60, "mason", children(CHILD), List.of(), List.of(new HistoricalFigure.Relationship("grudge", OTHER))),
				child(CHILD, "ast ironhand", 30, "standard", PARENT), person(OTHER, "kol coalbeard", 50, "farmer", List.of(), List.of(), List.of()));
			Chronicler chronicler = new Chronicler(world, List.of(), seed);
			HistoricalEvent feud = find(chronicler.pass(caring(), List.of(slew(PARENT))), Events.FEUD, CHILD).orElse(null);
			if (feud == null) continue;
			feuds++;
			assertEquals(OTHER, feud.fields().getInt("target_hfid"));
			assertTrue(told(chronicler, feud).contains("Kol Coalbeard"), told(chronicler, feud));
			assertTrue(chronicler.history().world().figure(CHILD).relationships().stream().anyMatch(r -> r.figureId() == OTHER && r.type().contains("grudge")));
		}
		assertTrue(feuds >= 2 && feuds <= 10, feuds + " of 12 went on with it");
	}

	@Test
	void familiesGoOnForGenerations() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 8);
		Map<String, Integer> counts = new TreeMap<>();
		int grandchildren = 0;
		for (int season = 0; season < 240; season++) {
			for (HistoricalEvent e : chronicler.pass(Shield.NONE, List.of())) {
				Fields f = e.fields();
				counts.merge(e.type(), 1, Integer::sum);
				if (e.isType(Events.FIGURE) && f.has(Events.OTHER_PARENT)) {
					HistoricalFigure one = chronicler.present().figure(f.getInt("parent_hfid")), two = chronicler.present().figure(f.getInt(Events.OTHER_PARENT));
					assertTrue(Ages.isGrown(one, e.year()) && Ages.isGrown(two, e.year()), "A child has a child");
					assertTrue(chronicler.present().figure(f.getInt("hfid")).figureLinks().size() == 2 && one.sex() != two.sex());
					counts.merge("birth", 1, Integer::sum);
					if (one.id() > sample.figures().stream().mapToInt(HistoricalFigure::id).max().orElseThrow()) grandchildren++;
				} else if (e.isType(Events.GREW_UP)) {
					HistoricalFigure figure = chronicler.present().figure(f.getInt("hfid"));
					assertTrue(e.year() - figure.birthYear() >= Ages.ADULT, "Grown up too soon");
					assertFalse(f.get("job").equals(Families.CHILD) || told(chronicler, e).isBlank());
				} else if (e.isType(Events.LINKED)) {
					assertTrue(Ages.isGrown(chronicler.present().figure(f.getInt("hfid")), e.year()) && Ages.isGrown(chronicler.present().figure(f.getInt("hfid_target")), e.year()), "A child married");
				} else if (e.isType(Events.FEUD)) {
					assertNotEquals(f.getInt("hfid"), f.getInt("target_hfid"));
				}
			}
		}
		System.out.println("60 years of families: " + counts + ", " + grandchildren + " children of those born since");
		assertTrue(chronicler.present().toWorld().figures().stream().filter(f -> f.isAlive() && Families.CHILD.equals(f.associatedType()))
			.noneMatch(f -> chronicler.present().homeOf(f.id()) >= 0 && chronicler.present().year() - f.birthYear() > Ages.ADULT + 1), "Someone never grows up");
		assertTrue(counts.getOrDefault("birth", 0) > 5 && counts.getOrDefault(Events.GREW_UP, 0) > 20 && counts.getOrDefault(Events.HANDED_ON, 0) > 2, counts.toString());
	}

	@Test
	void homeDecidesWhatStrangersThink() {
		DfWorld world = with(person(PARENT, "domas ironhand", 60, "mason", children(CHILD), List.of(), List.of()), child(CHILD, "ast ironhand", 30, "standard", PARENT));
		HistoricalFigure child = world.figure(CHILD);
		Regard liked = Lineage.upbringing(world, child, Set.of(), id -> id == PARENT ? 60 : 0);
		assertEquals(24, liked.score());
		assertEquals(List.of("My father, Domas Ironhand, told me about you."), liked.memories());
		assertTrue(Lineage.upbringing(world, child, Set.of(), id -> id == PARENT ? -60 : 0).memories().getFirst().endsWith("warned me about you."));
		assertEquals(Regard.NEW, Lineage.upbringing(world, child, Set.of(), id -> id == PARENT ? 5 : 0), "Nobody talks about a stranger at home");
		assertEquals(Regard.NEW, Lineage.upbringing(world, child, Set.of(OTHER), id -> 0));
		List<Lineage.Relative> tree = Lineage.tree(new History(world), child);
		assertEquals(List.of(new Lineage.Relative(1, "Domas Ironhand", "father", "mason, 60", true)), tree);
		assertTrue(Ties.of(new History(world), child, List.of()).stream().anyMatch(t -> t.other() == PARENT && t.kind() == Tie.Kind.PARENT));
	}
}
