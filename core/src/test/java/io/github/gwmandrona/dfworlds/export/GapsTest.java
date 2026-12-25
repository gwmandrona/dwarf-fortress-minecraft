package io.github.gwmandrona.dfworlds.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.beast.Attack;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.creature.BeastKind;
import io.github.gwmandrona.dfworlds.lore.Book;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.season.Calendar;
import io.github.gwmandrona.dfworlds.season.Festival;
import io.github.gwmandrona.dfworlds.season.Season;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.Caverns;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.Quest;
import io.github.gwmandrona.dfworlds.story.QuestMaker;
import io.github.gwmandrona.dfworlds.story.Residents;
import io.github.gwmandrona.dfworlds.story.Rumors;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Invented records in the shape a real export has them, added to the sample, which is tidier than the game. */
class GapsTest {
	private static final String SAMPLE = "sample-00125-01-01";
	private static final int TOWN = 900, CAMP = 901, REFUGE = 902, EMPTY_CAMP = 903, MONASTERY = 904, MYSTERY = 905, LAIR = 906;
	private static final int COUNCIL = 900, GANG = 901, FUGITIVES = 902, GONE = 903;
	private static final int BAKER = 9000, MOVER = 9001, ROBBER = 9002, FUGITIVE = 9003, GUARDIAN = 9004, LIZARD = 9005, FUNGUS = 9006, DEEP = 9007, HAG = 9008;
	private static final int BRACELET = 900, SHARD = 901, BINDING = 902, SECRETS = 903;

	@TempDir
	Path folder;
	private final StringBuilder sites = new StringBuilder(), owners = new StringBuilder(), groups = new StringBuilder(), figures = new StringBuilder(),
		races = new StringBuilder(), events = new StringBuilder(), artifacts = new StringBuilder(), items = new StringBuilder(), creatures = new StringBuilder();
	private int nextEvent = 90_000;
	private DfWorld world;
	private History history;

	private void site(int id, String type, int founder, int owner) {
		sites.append("<site><id>%d</id><type>%s</type><name>place%d</name><coords>%d,3</coords><rectangle>50,50:50,50</rectangle></site>\n".formatted(id, type, id, id - 895));
		owners.append("<site><id>%d</id><civ_id>%d</civ_id>%s</site>\n".formatted(id, founder, owner < 0 ? "" : "<cur_owner_id>" + owner + "</cur_owner_id>"));
	}

	private void group(int id, String type) {
		groups.append("<entity><id>%d</id><race>human</race><type>%s</type></entity>\n".formatted(id, type));
	}

	private void figure(int id, String race, String readable, int group, String more) {
		figures.append("<historical_figure><id>%d</id><name>someone%d</name><race>%s</race><caste>MALE</caste><birth_year>90</birth_year><death_year>-1</death_year>%s%s</historical_figure>\n"
			.formatted(id, id, race, group < 0 ? "" : "<entity_link><link_type>member</link_type><entity_id>" + group + "</entity_id></entity_link>", more));
		races.append("<historical_figure><id>%d</id><sex>1</sex><race>%s</race></historical_figure>\n".formatted(id, readable));
	}

	private void state(int figure, String state, int year, int site, int cavern) {
		events.append(("<historical_event><id>%d</id><year>%d</year><seconds72>-1</seconds72><type>change hf state</type><hfid>%d</hfid><state>%s</state>"
			+ "<site_id>%d</site_id><subregion_id>-1</subregion_id><feature_layer_id>%d</feature_layer_id><coords>-1,-1</coords></historical_event>\n")
			.formatted(nextEvent++, year, figure, state, site, cavern));
	}

	private void artifact(int id, String name, String text, int site, String item) {
		artifacts.append("<artifact><id>%d</id>%s<item><name_string>%s</name_string></item><site_id>%d</site_id></artifact>\n"
			.formatted(id, name.isEmpty() ? "" : "<name>" + name + "</name>", text, site));
		items.append("<artifact><id>%d</id>%s</artifact>\n".formatted(id, item));
	}

	private static String link(int site) {
		return "<site_link><link_type>lair</link_type><site_id>" + site + "</site_id></site_link>";
	}

	private void write(String ending, Object... sections) throws IOException {
		String text;
		try (InputStream in = getClass().getResourceAsStream("/dfworlds/sample/" + SAMPLE + ending)) {
			text = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
		}
		for (int i = 0; i < sections.length; i += 2) {
			String end = "</" + sections[i] + ">";
			assertTrue(text.contains(end), end);
			text = text.replace(end, sections[i + 1] + end);
		}
		// The sample does not say who can speak.
		text = text.replaceAll("<creature_id>(DWARF|HUMAN|ELF|GOBLIN|KOBOLD)</creature_id>", "$0<has_any_intelligent_speaks/>");
		Files.write(folder.resolve("region1-00200-01-01" + ending), text.getBytes(StandardCharsets.ISO_8859_1));
	}

	@BeforeEach
	void read() throws IOException {
		site(TOWN, "town", COUNCIL, COUNCIL);
		site(CAMP, "camp", GANG, -1);
		site(REFUGE, "camp", FUGITIVES, -1);
		site(EMPTY_CAMP, "camp", GONE, -1);
		site(MONASTERY, "monastery", COUNCIL, -1);
		site(MYSTERY, "mysterious lair", COUNCIL, -1);
		site(LAIR, "lair", -1, -1);
		group(COUNCIL, "sitegovernment");
		group(GANG, "nomadicgroup");
		group(FUGITIVES, "nomadicgroup");
		group(GONE, "nomadicgroup");
		groups.append("""
			<entity><id>950</id><race>human</race><type>civilization</type>
			<occasion><id>0</id><name>The Tin Festival</name><event>3</event><schedule><id>0</id><type>foot_race</type><feature><type>banners</type></feature></schedule>
			<schedule><id>1</id><type>poetry_recital</type></schedule></occasion>
			<occasion><id>1</id><name>The Walled Celebration</name></occasion></entity>
			""");
		events.append("<historical_event><id>99001</id><year>90</year><seconds72>210000</seconds72><type>competition</type><civ_id>950</civ_id><occasion_id>0</occasion_id><schedule_id>0</schedule_id><site_id>-1</site_id></historical_event>\n");
		creatures.append("""
			<creature><creature_id>GREAT_LIZARD</creature_id><name_singular>great lizard</name_singular></creature>
			<creature><creature_id>FUNGUS_MAN</creature_id><name_singular>fungus man</name_singular></creature>
			""");
		figure(BAKER, "HUMAN", "human", COUNCIL, "");
		figure(MOVER, "HUMAN", "human", COUNCIL, "");
		state(MOVER, "settled", 95, MONASTERY, -1);
		figure(ROBBER, "HUMAN", "human", GANG, "");
		figure(FUGITIVE, "HUMAN", "human", FUGITIVES, "");
		state(FUGITIVE, "refugee", 110, -1, -1);
		figure(GUARDIAN, "HUMAN", "human", -1, link(MYSTERY) + "<active_interaction>MYTHICAL_1_2</active_interaction>");
		figure(LIZARD, "GREAT_LIZARD", "great lizard", -1, link(LAIR));
		figure(FUNGUS, "FUNGUS_MAN", "fungus man", COUNCIL, "");
		figure(DEEP, "FORGOTTEN_BEAST_9", "forgotten beast", -1, "");
		state(DEEP, "wandering", 1, -1, 1);
		figure(HAG, "NIGHT_CREATURE_4", "moor hag", -1, "");
		artifact(BRACELET, "", "primeval chaos bracelet", MYSTERY, "<item_type>bracelet</item_type><mat>primeval chaos</mat>");
		artifact(SHARD, "", "primeval chaos", MYSTERY, "<mat>primeval chaos</mat>");
		artifact(BINDING, "stonebound", "kodkedist", TOWN, "<item_type>slab</item_type><item_description>i am mub, once of the underworld. by urist, i bind myself to this place.</item_description><mat>slate</mat>");
		artifact(SECRETS, "deathword", "kodkedist", TOWN, "<item_type>slab</item_type><item_description>the secrets of life and death</item_description><mat>slate</mat>");
		events.append("<historical_event><id>99000</id><year>100</year><seconds72>5</seconds72><type>hf died</type><hfid>99999</hfid><slayer_hfid>%d</slayer_hfid><site_id>%d</site_id><cause>struck</cause></historical_event>\n"
			.formatted(DEEP, TOWN));
		write("-legends.xml", "sites", sites, "historical_figures", figures, "historical_events", events, "artifacts", artifacts);
		write("-legends_plus.xml", "sites", owners, "historical_figures", races, "entities", groups, "artifacts", items, "creature_raw", creatures);
		write("-world_map.csv");
		// What dfhack/dfworlds-beasts.lua made, see tools/make_test_beasts.lua.
		try (InputStream described = GapsTest.class.getResourceAsStream("/beasts/region1-00200-01-01-beasts.tsv")) {
			Files.copy(described, folder.resolve("region1-00200-01-01-beasts.tsv"));
		}
		world = new ExportLibrary(folder).load("region1-00200-01-01");
		history = new History(world);
	}

	private int home(int figure) {
		return history.homeOf(world.figure(figure)).map(Site::id).orElse(-1);
	}

	@Test
	void peopleWhoNeverMovedLiveWhereTheirGroupDoes() {
		assertEquals(TOWN, home(BAKER));
		assertEquals(TOWN, home(FUNGUS));
		assertEquals(CAMP, home(ROBBER));
		assertEquals(REFUGE, home(FUGITIVE));
		assertEquals(MONASTERY, home(MOVER), "A recorded move counts for more");
		assertTrue(world.events().stream().allMatch(e -> e.id() != -1), "-1 means nothing");
		assertEquals(world.events().size(), world.events().stream().mapToInt(e -> e.id()).distinct().count());
	}

	@Test
	void holidaysAreKeptWhenTheyAlwaysWere() {
		Calendar calendar = new Calendar(world);
		assertTrue(calendar.hasNames());
		Festival tin = calendar.festival(TOWN, 950, "HUMAN", 200, Season.AUTUMN);
		assertEquals("the Tin Festival", tin.within());
		assertEquals("a foot race, poetry and dancing", tin.program());
		assertTrue(tin.ancient());
		// Nobody ever saw this one, so it is somewhere in the year.
		assertEquals(1, Stream.of(Season.values()).filter(s -> calendar.festival(TOWN, 950, "HUMAN", 200, s).name().equals("The Walled Celebration")).count());
		assertEquals("The Midwinter Feast", calendar.festival(TOWN, 950, "HUMAN", 200, Season.WINTER).name());
	}

	@Test
	void campsBelongToWhoeverMadeThem() {
		assertEquals(GANG, world.site(CAMP).ownerId());
		assertEquals(SiteFate.Kind.STANDING, SiteFate.of(history, world.site(CAMP)).kind());
		assertTrue(Outlaws.isBandit(history, world.figure(ROBBER)));
		assertEquals(SiteFate.Kind.ABANDONED, SiteFate.of(history, world.site(EMPTY_CAMP)).kind());
		assertEquals(COUNCIL, world.site(MONASTERY).ownerId());
	}

	@Test
	void thoseWhoFledAreNoBandits() {
		assertTrue(Outlaws.isRefuge(world.site(REFUGE)));
		assertFalse(Outlaws.isCamp(world.site(REFUGE)));
		assertFalse(Outlaws.isBandit(history, world.figure(FUGITIVE)));
		assertEquals(List.of(world.figure(FUGITIVE)), new Residents(history).of(REFUGE));
	}

	@Test
	void guardiansKeepTheirTreasure() {
		assertEquals(SiteFate.Kind.WILD, SiteFate.of(history, world.site(MYSTERY)).kind());
		assertEquals(2, Beasts.guardianRank(world.figure(GUARDIAN)));
		assertFalse(Beasts.isBeast(world.figure(GUARDIAN)));
		assertTrue(Outlaws.isBandit(history, world.figure(GUARDIAN)));
		assertEquals("the bracelet of primeval chaos", world.artifact(BRACELET).name());
		assertEquals("the shard of primeval chaos", world.artifact(SHARD).name());
		String words = new Rumors(history, new QuestMaker(history, new Residents(history)), List.of()).about(MYSTERY).orElseThrow().words();
		assertTrue(words.contains("Someone9004 guards the place"), words);
	}

	@Test
	void animalsAreBeastsUnlessAPeopleTookThemIn() {
		assertTrue(Beasts.isBeast(world.figure(LIZARD)));
		assertFalse(Beasts.isBeast(world.figure(FUNGUS)));
		assertFalse(Beasts.isBeast(world.figure(BAKER)));
		assertEquals("moor hag", Names.race(world.figure(HAG)));
		assertEquals(BeastKind.Body.BEAR, BeastKind.of("GIANT_BEAR_POLAR").body());
		assertEquals(BeastKind.Body.WOLF, BeastKind.of("GIANT_DINGO").body());
	}

	@Test
	void forgottenBeastsAreInTheCavernWhereTheyWereSeen() {
		HistoricalFigure beast = world.figure(DEEP);
		assertEquals(1, Caverns.layerOf(beast));
		Coord under = world.undergroundRegions().stream().filter(r -> r.id() == 1).findFirst().orElseThrow().tiles().getFirst();
		assertTrue(Caverns.isUnder(world, beast, under));
		assertFalse(Caverns.isUnder(world, beast, new Coord(-5, -5)));
		Quest hunt = new QuestMaker(history, new Residents(history)).open(List.of()).stream().filter(q -> q.targetId() == DEEP).findFirst().orElseThrow();
		assertTrue(hunt.plea().contains("It was last seen in the second cavern"), hunt.plea());
	}

	@Test
	void forgottenBeastsLookLikeTheGameSaysTheyDo() {
		assertEquals("A great one-eyed tick. It has two long, spiral horns and it moves deliberately. Its rose taupe exoskeleton is leathery. Beware its fire!",
			world.creature("FORGOTTEN_BEAST_9").description());
		Form form = Forms.of(world, world.figure(DEEP)).orElseThrow();
		assertEquals("tick", form.animal());
		assertEquals(Attack.FIRE, form.attack());
		assertTrue(Forms.of(world, world.figure(LIZARD)).isEmpty());
		Quest hunt = new QuestMaker(history, new Residents(history)).open(List.of()).stream().filter(q -> q.targetId() == DEEP).findFirst().orElseThrow();
		assertTrue(hunt.plea().contains("Those who saw it speak of a one-eyed tick with two long, spiral horns."), hunt.plea());
	}

	@Test
	void onlySomeSlabsTeach() {
		assertTrue(history.library().scribe().teaches(world.artifact(SECRETS)));
		assertFalse(history.library().scribe().teaches(world.artifact(BINDING)));
		Book words = history.library().scribe().read(world.artifact(BINDING)).orElseThrow();
		assertFalse(words.teaches());
		assertTrue(String.join(" ", words.pages()).contains("I bind myself to this place"), words.toString());
	}
}
