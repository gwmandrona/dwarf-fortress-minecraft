package io.github.gwmandrona.dfworlds.story;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.model.*;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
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
		w.writtenContents = List.of(new WrittenContent(300, "on dawn", "poem", SON));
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
		assertTrue(story.contains("In the year 80, the dragon Tekkud the Fiery laid waste to Ashford."));
		assertTrue(new Teller(history).storyOf(burned, 99).contains(
			"In the year 80, the dragon Tekkud the Fiery killed Urist the Old in Ashford."));
	}

	@Test
	void everyTowerHasATower() {
		Site tower = site(77, "tower", "the grim spire", 2, CIV);
		TownPlan plan = TownPlan.of(history, new Residents(history), tower);
		assertEquals(1, plan.plots().stream().filter(p -> p.use() == TownPlan.Use.TOWER).count());
	}

	@Test
	void tellsWhatRealExportsRecord() {
		assertTold("In the year 50, Urist the Old was killed by a cave dragon in Oakhall.", "hf died", "hfid", "101", "slayer_hfid", "-1", "slayer_race", "CAVE_DRAGON", "site_id", "1", "cause", "struck");
		assertTold("In the year 50, Urist the Old was struck down in Oakhall.", "hf died", "hfid", "101", "slayer_hfid", "-1", "slayer_race", "-1", "site_id", "1", "cause", "struck");
		assertTold("In the year 50, Urist the Old was crucified in Oakhall by Snodub Cruelhand.", "hf died", "hfid", "101", "slayer_hfid", "103", "site_id", "1", "cause", "exec crucified");
		assertTold("In the year 50, the dragon Tekkud the Fiery devoured a goat in Oakhall.", "creature devoured", "victim", "-1", "race", "goat", "eater", "100", "site_id", "1");
		assertTold("In the year 50, Snodub Cruelhand stole river spirits from Oakhall.", "item stolen", "histfig", "103", "item_type", "drink", "mat", "river spirits", "site", "1");
		assertTold("In the year 50, Atis Goldvault was taken by a fey mood in Oakhall.", "change hf state", "hfid", "102", "mood", "fey", "site_id", "1");
		assertTold("In the year 50, Atis Goldvault was possessed by unknown forces in Oakhall.", "change hf state", "hfid", "102", "mood", "possessed", "site_id", "1");
		assertTold("In the year 50, the Spiteful Claws fought the Union of Oaks in the open field.", "field battle", "attacker_civ_id", "11", "defender_civ_id", "10");
		assertTold("In the year 50, the Spiteful Claws impaled the bodies of the fallen in Oakhall.", "body abused", "civ", "11", "abuse_type", "impaled", "site_id", "1");
		assertTold("In the year 50, the Union of Oaks built a road from Oakhall to Ashford.", "created world construction", "civ_id", "10", "site_id1", "1", "site_id2", "2");
		assertTold("In the year 50, Snodub Cruelhand turned Atis Goldvault into a moor hag.", "changed creature type", "changer_hfid", "103", "changee_hfid", "102", "new_race", "NIGHT_CREATURE_4", "new_race", "moor hag");
		assertTold("In the year 50, Atis Goldvault gave the Lost Sun to Fikod the Heir.", "artifact given", "artifact_id", "200", "giver_hist_figure_id", "102", "receiver_hist_figure_id", "105");
	}

	private void assertTold(String expected, String type, String... pairs) {
		assertEquals(expected, new Teller(history).tell(event(99, type, 50, pairs)).orElse(""));
	}

	@Test
	void smallerMomentsAreToldWhenTheirPeopleAreKnown() {
		assertTold("In the year 50, Snodub Cruelhand wounded Atis Goldvault in Oakhall.",
			"hf wounded", "woundee_hfid", "102", "wounder_hfid", "103", "site_id", "1");
		assertTold("", "hf wounded", "woundee_hfid", "102", "wounder_hfid", "-1", "site_id", "1");
		assertTold("In the year 50, Snodub Cruelhand was convicted of theft.", "hf convicted", "convicted_hfid", "103", "crime", "theft");
		assertTold("In the year 50, Urist the Old cursed Atis Goldvault to live as a vampire.",
			"hf does interaction", "doer_hfid", "101", "target_hfid", "102", "interaction", "DEITY_CURSE_VAMPIRE_1");
		assertTold("", "hf does interaction", "doer_hfid", "101", "target_hfid", "102", "interaction", "SECRET_1");
		assertTold("In the year 50, Snodub Cruelhand profaned the Hall of Dawn in Oakhall.",
			"hf profaned structure", "hist_fig_id", "103", "site_id", "1", "structure_id", "0");
		assertTold("In the year 50, the people of Oakhall rose against the Union of Oaks.",
			"insurrection started", "target_civ_id", "10", "site_id", "1");
		assertTold("In the year 50, Fikod the Heir recovered the Lost Sun in Ashford.",
			"artifact recovered", "artifact_id", "200", "hist_figure_id", "105", "site_id", "2");
		assertTold("In the year 50, Fikod the Heir wrote On Dawn in Oakhall.",
			"written content composed", "hist_figure_id", "105", "wc_id", "300", "site_id", "1");
		assertTold("", "written content composed", "hist_figure_id", "105", "wc_id", "301", "site_id", "1");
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

	/** Walks through the halls as a player would, a block at a time, up or down one step. */
	@Test
	void everyUndergroundRoomCanBeReachedFromTheGate() {
		for (SiteFate.Kind kind : List.of(SiteFate.Kind.STANDING, SiteFate.Kind.RAVAGED, SiteFate.Kind.SACKED, SiteFate.Kind.ABANDONED)) {
			Site fortress = site(TOWN, "fortress", "deephold", 1, CIV);
			TownPlan open = TownPlan.first(history, residents, fortress);
			TownPlan plan = new TownPlan(TOWN, new SiteFate(kind, 1, -1), open.plots(), true, open.radius());
			for (int drop : new int[] {20, 21, 33, 48}) {
				Map<List<Integer>, Builder.Part> blocks = new HashMap<>();
				Halls.carve(plan, drop, (x, y, z, part) -> {
					blocks.put(List.of(x, y, z), part);
					if (part == Builder.Part.DOOR) blocks.put(List.of(x, y + 1, z), part);
				});
				Set<List<Integer>> seen = walk(blocks, drop);
				// From the gate's floor, the only way into the stairwell is where the steps begin.
				for (int x = -2; x <= 2; x++) {
					for (int z = -2; z <= 2; z++) {
						boolean edge = Math.max(Math.abs(x), Math.abs(z)) == 2;
						if (!edge || x == -2 && z == -2) continue;
						for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
							int fromX = x + d[0], fromZ = z + d[1];
							if (Math.max(Math.abs(fromX), Math.abs(fromZ)) == 2) continue;
							assertEquals(Builder.Part.WALL, blocks.get(List.of(fromX, drop + 1, fromZ)), "Open edge at " + fromX + ", " + fromZ);
						}
					}
				}
				for (TownPlan.Plot plot : plan.plots()) {
					if (plot.use() == TownPlan.Use.GATE) continue;
					assertTrue(seen.contains(List.of(plot.x(), 1, plot.z())), kind + ", drop " + drop + ": no way to " + plot);
				}
				assertTrue(blocks.keySet().stream().allMatch(b -> Math.max(Math.abs(b.get(0)), Math.abs(b.get(2))) <= plan.radius()));
			}
		}
	}

	private static Set<List<Integer>> walk(Map<List<Integer>, Builder.Part> blocks, int drop) {
		Set<List<Integer>> seen = new HashSet<>();
		ArrayDeque<List<Integer>> next = new ArrayDeque<>(List.of(List.of(-2, drop + 1, -2)));
		while (!next.isEmpty()) {
			List<Integer> at = next.poll();
			if (!seen.add(at)) continue;
			for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
				for (int dy = -1; dy <= 1; dy++) {
					int x = at.get(0) + d[0], y = at.get(1) + dy, z = at.get(2) + d[1];
					// Above the gate's floor there is open air that the halls do not write.
					boolean room = free(blocks, x, y, z, drop) && free(blocks, x, y + 1, z, drop);
					// Climbing or dropping a step takes room above the lower of the two.
					boolean headroom = dy == 0 || free(blocks, dy > 0 ? at.get(0) : x, at.get(1) + (dy > 0 ? 2 : 1), dy > 0 ? at.get(2) : z, drop);
					if (room && headroom && !free(blocks, x, y - 1, z, drop)) next.add(List.of(x, y, z));
				}
			}
		}
		return seen;
	}

	@Test
	void aStairLeadsFromTheHallsToDryCavernFloor() {
		Site fortress = site(TOWN, "fortress", "deephold", 1, CIV);
		TownPlan plan = TownPlan.first(history, residents, fortress);
		int hallY = 70;
		for (int side : new int[] {1, -1}) {
			for (int depth = 40; depth < 53; depth++) {
				int floor = hallY - depth;
				// The cavern starts some way out on one side of the halls, and slopes a little.
				DeepStair.CavernFloor cavern = (x, z) -> z * side > plan.radius() + 20 ? OptionalInt.of(floor - Math.floorMod(x, 2)) : OptionalInt.empty();
				DeepStair way = DeepStair.find(plan, 0, 0, hallY, (x, z) -> 100, cavern).orElseThrow();
				assertEquals(side, way.side());
				assertEquals(depth, way.drop());
				Map<List<Integer>, Builder.Part> blocks = new HashMap<>();
				Builder.Sink sink = (x, y, z, part) -> {
					blocks.put(List.of(x, y, z), part);
					if (part == Builder.Part.DOOR || part == Builder.Part.IRON_DOOR) blocks.put(List.of(x, y + 1, z), part);
				};
				// Every state of repair gets its turn.
				SiteFate.Kind fate = List.of(SiteFate.Kind.STANDING, SiteFate.Kind.RAVAGED, SiteFate.Kind.SACKED, SiteFate.Kind.ABANDONED).get(depth % 4);
				Halls.carve(plan.shownAs(fate), 30, sink);
				Halls.descend(plan.shownAs(fate), way, sink);
				Set<List<Integer>> seen = walk(blocks, 30);
				List<Integer> edge = List.of(way.x(), 1 - depth, way.z(plan) + side * DeepStair.PLATFORM);
				assertTrue(seen.contains(edge), "No way down to " + edge + " by " + way);
				assertTrue(seen.contains(List.of(way.x() + DeepStair.PLATFORM, 1 - depth, way.z(plan))), "Only one way out of " + way);
				assertEquals(fate == SiteFate.Kind.STANDING, blocks.containsValue(Builder.Part.IRON_DOOR));
			}
		}
		assertTrue(DeepStair.find(plan, 0, 0, hallY, (x, z) -> 100, (x, z) -> OptionalInt.empty()).isEmpty());
		// A pocket too small to be worth the climb.
		assertTrue(DeepStair.find(plan, 0, 0, hallY, (x, z) -> 100,
			(x, z) -> Math.floorMod(x, 64) < 16 && Math.floorMod(z, 64) < 16 ? OptionalInt.of(0) : OptionalInt.empty()).isEmpty());
		// The hillside is too low for a tunnel.
		assertTrue(DeepStair.find(plan, 0, 0, hallY, (x, z) -> 74, (x, z) -> OptionalInt.of(0)).isEmpty());
	}

	/** Walks from the square, only along what is kept clear, to every door. */
	@Test
	void streetsLeadToEveryDoor() {
		TownPlan plan = TownPlan.first(history, residents, site(TOWN, "town", "oakhall", 1, CIV));
		Set<List<Integer>> seen = new HashSet<>();
		ArrayDeque<List<Integer>> next = new ArrayDeque<>(List.of(List.of(0, 0)));
		while (!next.isEmpty()) {
			List<Integer> at = next.poll();
			int x = at.get(0), z = at.get(1);
			boolean wall = plan.plots().stream().anyMatch(p -> Math.abs(x - p.x()) <= p.width() / 2 && Math.abs(z - p.z()) <= p.depth() / 2);
			if (wall || !Streets.covers(plan, false, x, z, 0) || !seen.add(at)) continue;
			assertTrue(Math.max(Math.abs(x), Math.abs(z)) <= Streets.reach(plan));
			next.addAll(List.of(List.of(x + 1, z), List.of(x - 1, z), List.of(x, z + 1), List.of(x, z - 1)));
		}
		for (TownPlan.Plot plot : plan.plots()) assertTrue(seen.contains(List.of(plot.x(), plot.z() + plot.depth() / 2 + 1)), "No street to " + plot);
		assertFalse(Streets.covers(plan, false, 0, Streets.reach(plan) + 3, 2));
		// Trees still grow behind the houses.
		TownPlan.Plot small = new TownPlan.Plot(TownPlan.Use.HOME, "", 16, 0, 7, 7, 1, -1);
		assertFalse(Streets.covers(new TownPlan(TOWN, plan.fate(), List.of(small), false, 40), false, 12, -4, 0));
	}

	private static Map<List<Integer>, Map.Entry<Halls.Section, Builder.Part>> halls(TownPlan plan, SiteFate.Kind fate) {
		Map<List<Integer>, Map.Entry<Halls.Section, Builder.Part>> blocks = new HashMap<>();
		Halls.carve(plan.shownAs(fate), 30, section -> (x, y, z, part) -> blocks.put(List.of(x, y, z), Map.entry(section, part)));
		Halls.descend(plan.shownAs(fate), new DeepStair(8, 1, 12, 40), section -> (x, y, z, part) -> blocks.put(List.of(x, y, z), Map.entry(section, part)));
		return blocks;
	}

	/** Damage and repair replace blocks, so each block has to belong to the same section whatever happens to the halls. */
	@Test
	void fallenHallsShowItInEverySection() {
		TownPlan plan = TownPlan.of(history, residents, site(TOWN, "fortress", "deephold", 1, CIV));
		var whole = halls(plan, SiteFate.Kind.STANDING);
		whole.forEach((at, block) -> assertTrue(block.getKey().equals(Halls.Section.CAVERN)
			|| Halls.contains(plan, 30, Optional.of(new DeepStair(8, 1, 12, 40)), at.get(0), at.get(1), at.get(2)), "Trees may grow into " + at));
		for (SiteFate.Kind fate : List.of(SiteFate.Kind.RAVAGED, SiteFate.Kind.SACKED, SiteFate.Kind.ABANDONED)) {
			var fallen = halls(plan, fate);
			Set<List<Integer>> missing = new HashSet<>(whole.keySet());
			missing.removeAll(fallen.keySet());
			assertEquals(Set.of(), missing);
			Map<Halls.Section, Integer> marks = new HashMap<>();
			fallen.forEach((at, block) -> {
				if (!whole.containsKey(at)) return;
				assertEquals(whole.get(at).getKey(), block.getKey(), "Another section owns " + at);
				Builder.Part before = whole.get(at).getValue(), after = block.getValue();
				if (before != after) marks.merge(block.getKey(), 1, Integer::sum);
				var below = whole.get(List.of(at.get(0), at.get(1) - 1, at.get(2)));
				boolean door = below != null && (below.getValue() == Builder.Part.DOOR || below.getValue() == Builder.Part.IRON_DOOR);
				assertFalse(before == Builder.Part.WALL && after == Builder.Part.AIR && !door, "A hole at " + at);
			});
			Set<Halls.Section> sections = whole.values().stream().map(Map.Entry::getKey).collect(java.util.stream.Collectors.toSet());
			assertTrue(sections.remove(Halls.Section.CAVERN));
			assertEquals(sections, marks.keySet(), fate + " leaves some places as they were");
			assertTrue(marks.get(Halls.Section.GREAT_HALL) > 40, fate + " hardly shows in the great hall: " + marks);
		}
	}

	private static boolean free(Map<List<Integer>, Builder.Part> blocks, int x, int y, int z, int drop) {
		Builder.Part part = blocks.get(List.of(x, y, z));
		return part == null ? y > drop && Math.max(Math.abs(x), Math.abs(z)) <= 2
			: part == Builder.Part.AIR || part == Builder.Part.DOOR || part == Builder.Part.LIGHT
				|| part == Builder.Part.IRON_DOOR || part == Builder.Part.BUTTON_NORTH || part == Builder.Part.BUTTON_SOUTH;
	}

	@Test
	void settlersComeForFreeBedsAndPlacesGrow() {
		assertEquals(0, Settlement.arrivals(8, 6));
		assertEquals(2, Settlement.arrivals(6, 8));
		assertEquals(3, Settlement.arrivals(6, 40));
		assertEquals(Settlement.HAMLET, Settlement.of(2));
		assertEquals(Settlement.VILLAGE, Settlement.of(12));
		assertEquals(Settlement.TOWN, Settlement.of(24));
	}

	private static DfWorld with(HistoricalEvent event, int owner) {
		DfWorld world = world();
		DfWorld.Builder w = new DfWorld.Builder();
		w.width = 10;
		w.height = 10;
		w.currentYear = 125;
		w.tiles = world.tiles();
		w.sites = world.sites().stream().map(s -> s.id() == TOWN ? site(TOWN, s.type(), s.name(), 1, owner) : s).toList();
		w.entities = List.copyOf(world.entities());
		w.figures = List.copyOf(world.figures());
		w.events = Stream.concat(world.events().stream(), Stream.of(event)).toList();
		return w.build();
	}

	@Test
	void townsShowWhatArmiesDidToThem() {
		assertEquals(SiteFate.Kind.STANDING, SiteFate.lookOf(history, history.site(TOWN).orElseThrow()));
		assertEquals(SiteFate.Kind.SACKED, SiteFate.lookOf(history, history.site(SACKED).orElseThrow()));
		History robbed = new History(with(event(20, "plundered site", 124, "attacker_civ_id", "11", "site_id", "1"), CIV));
		assertEquals(SiteFate.Kind.PLUNDERED, SiteFate.lookOf(robbed, robbed.site(TOWN).orElseThrow()));
		assertEquals(SiteFate.Kind.STANDING, SiteFate.of(robbed, robbed.site(TOWN).orElseThrow()).kind());
		History healed = new History(with(event(20, "plundered site", 123, "attacker_civ_id", "11", "site_id", "1"), CIV));
		assertEquals(SiteFate.Kind.STANDING, SiteFate.lookOf(healed, healed.site(TOWN).orElseThrow()));
		assertEquals(-1, SiteFate.conquerorOf(robbed, robbed.site(TOWN).orElseThrow()));
	}

	@Test
	void plunderLeavesHousesToLiveIn() {
		int robbed = 0, open = 0;
		for (int seed = 0; seed < 200; seed++) {
			Map<List<Integer>, Builder.Part> whole = new HashMap<>(), now = new HashMap<>();
			TownPlan.Plot plot = new TownPlan.Plot(TownPlan.Use.HOME, "", 0, 0, 9, 9, 2, -1);
			Builder.build(plot, SiteFate.Kind.STANDING, seed, (x, y, z, part) -> whole.put(List.of(x, y, z), part));
			Builder.build(plot, SiteFate.Kind.PLUNDERED, seed, (x, y, z, part) -> now.put(List.of(x, y, z), part));
			assertEquals(whole.keySet(), now.keySet());
			if (!whole.equals(now)) robbed++;
			if (now.get(List.of(0, 1, 4)) == Builder.Part.AIR) open++;
			long changed = whole.entrySet().stream().filter(e -> e.getValue() != now.get(e.getKey())).count();
			assertTrue(changed < whole.size() / 4, changed + " of " + whole.size() + " blocks");
			whole.forEach((at, part) -> {
				if (Set.of(Builder.Part.BED, Builder.Part.LIGHT, Builder.Part.LADDER, Builder.Part.TABLE, Builder.Part.FLOOR).contains(part)) assertEquals(part, now.get(at));
			});
			assertEquals(Builder.Part.ROOF, now.get(List.of(0, 8, 0)), "The lamp falls down");
		}
		assertTrue(robbed > 90 && robbed < 150, robbed + " of 200 robbed");
		assertTrue(open > 40 && open < robbed, open + " doors broken");
	}

	@Test
	void everyBuildingCanBeEnteredAndRuinsLookDifferent() {
		TownPlan.Plot plot = new TownPlan.Plot(TownPlan.Use.HOME, "", 0, 0, 9, 9, 2, -1);
		Map<SiteFate.Kind, Map<Builder.Part, Integer>> counts = new HashMap<>();
		for (SiteFate.Kind kind : SiteFate.Kind.values()) {
			Map<List<Integer>, Builder.Part> blocks = new HashMap<>();
			Builder.build(plot, kind, 7, (x, y, z, part) -> blocks.put(List.of(x, y, z), part));
			boolean open = blocks.get(List.of(0, 1, 4)) == Builder.Part.AIR;
			// Robbers break some doors.
			if (kind != SiteFate.Kind.PLUNDERED) assertEquals(kind.ruined(), open);
			if (open) assertEquals(Builder.Part.AIR, blocks.get(List.of(0, 2, 4)));
			else assertEquals(Builder.Part.DOOR, blocks.get(List.of(0, 1, 4)));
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
