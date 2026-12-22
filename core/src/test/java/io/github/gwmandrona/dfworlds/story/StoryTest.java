package io.github.gwmandrona.dfworlds.story;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.model.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class StoryTest {
	private static final int TOWN = 1, BURNED = 2, LAIR = 3, SACKED = 4, EMPTY = 5;
	private static final int CIV = 10, GOBLINS = 11;
	private static final int DRAGON = 100, KING = 101, WIDOW = 102, MURDERER = 103, VICTIM = 104, SON = 105;
	private static final int CROWN = 200;

	private static Fields fields(String... pairs) {
		List<String> keys = new ArrayList<>(), values = new ArrayList<>();
		for (int i = 0; i < pairs.length; i += 2) {
			keys.add(pairs[i]);
			values.add(pairs[i + 1]);
		}
		return new Fields(keys, values);
	}

	private static Site site(int id, String type, String name, int x, int owner) {
		return new Site(id, type, name, new Coord(x, 5), null, CIV, owner,
			id == TOWN ? List.of(new Structure(0, "temple", "the hall of dawn", "", -1, -1, List.of(), Fields.EMPTY)) : List.of(), Fields.EMPTY);
	}

	private static HistoricalFigure figure(int id, String name, String race, int death, int home, String link, int linked) {
		return new HistoricalFigure(id, name, race, "DEFAULT", -1, 1, death, "standard", false, false, List.of(), List.of(),
			home < 0 ? List.of() : List.of(new HistoricalFigure.SiteLink("home", home, -1, -1)),
			linked < 0 ? List.of() : List.of(new HistoricalFigure.FigureLink(link, linked, 100)),
			List.of(), List.of(), List.of(), Fields.EMPTY);
	}

	private static HistoricalEvent event(int id, String type, int year, String... pairs) {
		return new HistoricalEvent(id, type, "", year, 0, fields(pairs));
	}

	private static DfWorld world() {
		DfWorld.Builder w = new DfWorld.Builder();
		w.width = 10;
		w.height = 10;
		w.currentYear = 125;
		w.tiles = IntStream.range(0, 100).mapToObj(i -> new WorldTile(i % 10, i / 10, Biome.GRASSLAND_TEMPERATE,
			50, 50, 120, false, false, false, 0, WorldTile.Peak.NONE, 0)).toList();
		w.sites = List.of(site(TOWN, "town", "oakhall", 1, CIV), site(BURNED, "hamlet", "ashford", 3, -1),
			site(LAIR, "lair", "the scorched maw", 5, -1), site(SACKED, "hillocks", "lowdelve", 7, -1),
			site(EMPTY, "hamlet", "stillwater", 8, -1));
		w.entities = List.of(
			new Entity(CIV, "the union of oaks", "DWARF", "civilization", List.of(), List.of(),
				List.of(new Entity.Assignment(0, 0, SON, -1)), List.of(), List.of(), List.of(), Fields.EMPTY),
			new Entity(GOBLINS, "the spiteful claws", "GOBLIN", "civilization", List.of(), List.of(), List.of(),
				List.of(), List.of(), List.of(), Fields.EMPTY));
		w.figures = List.of(figure(DRAGON, "tekkud the fiery", "DRAGON", -1, LAIR, "", -1),
			figure(KING, "urist the old", "DWARF", 80, -1, "child", SON),
			figure(WIDOW, "atis goldvault", "DWARF", -1, TOWN, "", -1),
			figure(MURDERER, "snodub cruelhand", "GOBLIN", -1, BURNED, "", -1),
			figure(VICTIM, "domas goldvault", "DWARF", 110, -1, "spouse", WIDOW),
			figure(SON, "fikod the heir", "DWARF", -1, TOWN, "father", KING));
		w.artifacts = List.of(new Artifact(CROWN, "the lost sun", "crown", "", "gold", "", BURNED, -1, Fields.EMPTY));
		w.events = List.of(
			event(1, "created site", 5, "civ_id", "10", "site_id", "2"),
			event(2, "hf died", 80, "hfid", "101", "slayer_hfid", "100", "site_id", "2", "cause", "dragonfire"),
			event(3, "hf destroyed site", 80, "attacker_hfid", "100", "site_id", "2"),
			event(4, "site died", 81, "civ_id", "10", "site_id", "2"),
			event(5, "destroyed site", 90, "attacker_civ_id", "11", "site_id", "4"),
			event(6, "hf died", 110, "hfid", "104", "slayer_hfid", "103", "site_id", "1", "cause", "murdered"),
			event(7, "artifact created", 20, "artifact_id", "200", "hist_figure_id", "101", "site_id", "2"));
		return w.build();
	}

	private final History history = new History(world());
	private final Residents residents = new Residents(history);
	private final QuestMaker quests = new QuestMaker(history, residents);

	private SiteFate fate(int site) {
		return SiteFate.of(history, history.site(site).orElseThrow());
	}

	private Quest quest(Quest.Kind kind) {
		return quests.open(List.of()).stream().filter(q -> q.kind() == kind).findFirst().orElseThrow();
	}

	@Test
	void placesEndTheWayHistorySays() {
		assertEquals(SiteFate.Kind.STANDING, fate(TOWN).kind());
		assertEquals(new SiteFate(SiteFate.Kind.RAVAGED, 80, DRAGON), fate(BURNED));
		assertEquals(new SiteFate(SiteFate.Kind.SACKED, 90, GOBLINS), fate(SACKED));
		assertEquals(SiteFate.Kind.WILD, fate(LAIR).kind());
		assertEquals(SiteFate.Kind.ABANDONED, fate(EMPTY).kind());
		assertEquals("Laid waste by Tekkud the Fiery in the year 80.", fate(BURNED).describe(history));
	}

	@Test
	void storyIsToldInOrderAndKeepsTheBigMoments() {
		Site burned = history.site(BURNED).orElseThrow();
		List<String> story = new Teller(history).storyOf(burned, 3);
		assertEquals(3, story.size());
		assertEquals("In the year 5, the Union of Oaks founded Ashford.", story.getFirst());
		assertTrue(story.contains("In the year 80, Tekkud the Fiery laid waste to Ashford."));
		assertTrue(new Teller(history).storyOf(burned, 99).contains(
			"In the year 80, Tekkud the Fiery the dragon killed Urist the Old in Ashford."));
	}

	@Test
	void peopleLiveInTownsWithTheLeaderFirst() {
		assertEquals(List.of(SON, WIDOW), residents.of(TOWN).stream().map(HistoricalFigure::id).toList());
		assertTrue(residents.of(BURNED).isEmpty());
		assertTrue(residents.of(LAIR).isEmpty());
	}

	@Test
	void familyAsksForTheDragonsHead() {
		Quest hunt = quest(Quest.Kind.SLAY_BEAST);
		assertEquals(DRAGON, hunt.targetId());
		assertEquals(LAIR, hunt.targetSiteId());
		assertEquals(SON, hunt.giverId());
		assertTrue(hunt.plea().contains("killed my parent, Urist the Old"), hunt.plea());
	}

	@Test
	void widowWantsTheMurderer() {
		Quest feud = quest(Quest.Kind.SETTLE_GRUDGE);
		assertEquals(MURDERER, feud.targetId());
		assertEquals(WIDOW, feud.giverId());
	}

	@Test
	void crownLiesInTheRuin() {
		Quest crown = quest(Quest.Kind.RECOVER_ARTIFACT);
		assertEquals(BURNED, crown.targetSiteId());
		assertEquals(TOWN, crown.giverSiteId());
	}

	@Test
	void deedsCloseQuestsAndJoinHistory() {
		Quest hunt = quest(Quest.Kind.SLAY_BEAST);
		Deed deed = hunt.deed(125, "Alex");
		assertTrue(quests.open(List.of(deed)).stream().noneMatch(q -> q.key().equals(hunt.key())));
		assertEquals("In the year 125, Alex slew Tekkud the Fiery in the Scorched Maw.", deed.tell(history));
		assertEquals(quests.open(List.of()), quests.open(List.of()));
	}

	@Test
	void buildingsNeverOverlapAndPlansRepeat() {
		for (Site site : history.world().sites()) {
			TownPlan plan = TownPlan.of(history, residents, site);
			assertEquals(plan, TownPlan.of(history, residents, site));
			for (TownPlan.Plot a : plan.plots()) {
				for (TownPlan.Plot b : plan.plots()) {
					if (a == b) continue;
					assertTrue(Math.abs(a.x() - b.x()) > (a.width() + b.width()) / 2
						|| Math.abs(a.z() - b.z()) > (a.depth() + b.depth()) / 2, a + " overlaps " + b);
				}
			}
		}
		TownPlan town = TownPlan.of(history, residents, history.site(TOWN).orElseThrow());
		assertTrue(town.plots().stream().anyMatch(p -> p.use() == TownPlan.Use.TEMPLE && p.name().equals("The Hall of Dawn")));
	}

	@Test
	void everyBuildingCanBeEnteredAndRuinsLookDifferent() {
		TownPlan.Plot plot = new TownPlan.Plot(TownPlan.Use.HOME, "", 0, 0, 9, 9, 2, -1);
		Map<SiteFate.Kind, Map<Builder.Part, Integer>> counts = new HashMap<>();
		for (SiteFate.Kind kind : SiteFate.Kind.values()) {
			Map<List<Integer>, Builder.Part> blocks = new HashMap<>();
			Builder.build(plot, kind, 7, (x, y, z, part) -> blocks.put(List.of(x, y, z), part));
			assertEquals(kind.ruined() ? Builder.Part.AIR : Builder.Part.DOOR, blocks.get(List.of(0, 1, 4)));
			assertEquals(Builder.Part.AIR, blocks.get(List.of(0, 1, 3)));
			Map<Builder.Part, Integer> count = counts.computeIfAbsent(kind, k -> new HashMap<>());
			blocks.values().forEach(part -> count.merge(part, 1, Integer::sum));
		}
		assertTrue(counts.get(SiteFate.Kind.RAVAGED).get(Builder.Part.SCORCHED) > 20);
		assertFalse(counts.get(SiteFate.Kind.RAVAGED).containsKey(Builder.Part.ROOF));
		assertTrue(counts.get(SiteFate.Kind.SACKED).get(Builder.Part.RUBBLE) > 0);
		assertTrue(counts.get(SiteFate.Kind.ABANDONED).get(Builder.Part.OVERGROWN) > 20);
	}
}
