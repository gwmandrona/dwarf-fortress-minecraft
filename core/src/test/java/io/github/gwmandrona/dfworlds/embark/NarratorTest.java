package io.github.gwmandrona.dfworlds.embark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.creature.SkillSheet;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.QuestMaker;
import io.github.gwmandrona.dfworlds.story.Residents;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NarratorTest {
	private static final SkillSheet SWORDS = new SkillSheet(Map.of(Skill.SWORDSMAN, SkillLevels.experienceFor(3)));

	@TempDir
	Path empty;

	private DfWorld sample() {
		return new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
	}

	private static Introduction tell(DfWorld world, int home, String race, Set<Integer> visited, Map<Integer, Integer> standing) {
		History history = new History(world);
		Residents residents = new Residents(history);
		return new Narrator(history, residents, new QuestMaker(history, residents).open(List.of()), new Narrator.Traveler(home, race, SWORDS,
			0, 0, visited, Set.of(), false, false, civ -> standing.getOrDefault(civ, 0), figure -> false)).tell();
	}

	private static List<String> titles(Introduction introduction) {
		return introduction.steps().stream().map(Introduction.Step::title).toList();
	}

	private static void assertReadable(Introduction introduction) {
		assertFalse(introduction.past().isEmpty());
		for (String each : List.of("unknown", "nameless", "forgotten", "null", "  ", "..")) {
			assertFalse(introduction.toString().contains(each), introduction.toString());
		}
	}

	@Test
	void everyHometownGivesAnIntroduction() {
		DfWorld world = sample();
		History history = new History(world);
		Peoples peoples = new Peoples(history, new Residents(history));
		for (People people : peoples.living()) {
			for (People.Home home : people.homes()) {
				Introduction told = tell(world, home.siteId(), people.race(), Set.of(home.siteId()), peoples.firstImpressions(world.entity(people.civId())));
				System.out.println(home.name() + " " + told);
				assertReadable(told);
				assertTrue(titles(told).contains("Talk to someone"), told.toString());
				assertEquals(!people.isGoblin(), titles(told).contains("Find company"), told.toString());
				assertTrue(told.steps().stream().noneMatch(Introduction.Step::done), told.toString());
				assertEquals(!people.enemies().isEmpty(), told.past().stream().anyMatch(p -> p.contains("at war")));
			}
		}
	}

	@Test
	void promisesStartAtHomeAndWithTheEasiest() {
		Introduction told = tell(sample(), 5, "HUMAN", Set.of(5), Map.of(1, 25));
		assertEquals(List.of("Talk to someone", "Make a promise", "Find company", "See another town"), titles(told));
		assertTrue(told.steps().get(1).how().contains(" of Ashenlantern needs help"), told.toString());
		assertFalse(told.steps().get(1).how().contains("Slay"), told.toString());
		assertTrue(told.steps().get(2).how().contains("They trust you"), told.toString());
	}

	@Test
	void outsidersLookForATownFirst() {
		Introduction told = tell(sample(), -1, "", Set.of(), Map.of());
		assertReadable(told);
		assertEquals("Find a town", titles(told).getFirst());
		assertFalse(titles(told).contains("See another town"));
		assertTrue(told.toString().contains("People only travel with those they trust"), told.toString());
		assertTrue(tell(sample(), -1, "", Set.of(5), Map.of()).steps().getFirst().done());
	}

	@Test
	void nobodyIsSentToAnEnemy() {
		// Everyone but the elves hates this one.
		Introduction told = tell(sample(), -1, "", Set.of(), Map.of(0, -60, 1, -60, 3, -60));
		assertTrue(told.steps().getFirst().how().startsWith("Silverlantern") || told.steps().getFirst().how().startsWith("Hollowtower"), told.toString());
		assertFalse(titles(told).contains("Make a promise"), told.toString());
	}

	private static DfWorld.Builder bare() {
		DfWorld.Builder world = new DfWorld.Builder();
		world.width = 10;
		world.height = 10;
		world.currentYear = 3;
		world.tiles = IntStream.range(0, 100).mapToObj(i -> new WorldTile(i % 10, i / 10, Biome.GRASSLAND_TEMPERATE,
			50, 50, 120, false, false, false, 0, WorldTile.Peak.NONE, 0)).toList();
		return world;
	}

	@Test
	void worldsWithGapsStillMakeSense() {
		assertEquals(List.of(), tell(bare().build(), -1, "", Set.of(), Map.of()).steps());

		DfWorld.Builder world = bare();
		world.entities = List.of(new Entity(1, "the bare hills", "HUMAN", "civilization", List.of(), List.of(), List.of(), List.of(),
			List.of(), List.of(), Fields.EMPTY));
		// A town without a name, one without people, and one whose only resident has no name.
		world.sites = List.of(site(1, "", 2, 1), site(2, "emptyholm", 4, 1), site(3, "quietfield", 8, 1));
		world.figures = List.of(figure(1, "someone", 1), figure(2, "", 3));
		Introduction told = tell(world.build(), 3, "HUMAN", Set.of(3), Map.of(1, 25));
		assertReadable(told);
		assertEquals(List.of("Talk to someone", "Find company"), titles(told));
		// Without DFHack's file, nobody knows who holds a town, and everyone is an outsider.
		world.sites = List.of(site(3, "quietfield", 8, -1));
		assertEquals(List.of(), tell(world.build(), -1, "", Set.of(), Map.of()).steps());
	}

	private static Site site(int id, String name, int x, int owner) {
		return new Site(id, "hamlet", name, new Coord(x, 5), null, 1, owner, List.of(), Fields.EMPTY);
	}

	private static HistoricalFigure figure(int id, String name, int home) {
		return new HistoricalFigure(id, name, "HUMAN", "DEFAULT", -1, 1, -1, "standard", false, false, List.of(), List.of(),
			List.of(new HistoricalFigure.SiteLink("home", home, -1, -1)), List.of(), List.of(), List.of(), List.of(), Fields.EMPTY);
	}

	@Test
	void theWelcomePageCountsWhatIsThere() {
		History history = new History(sample());
		Setting setting = new Peoples(history, new Residents(history)).setting();
		System.out.println(setting);
		assertEquals(125, setting.year());
		assertEquals(15, setting.towns());
		assertTrue(setting.ruins() > 0 && setting.beasts() >= 3, setting.toString());
	}
}
