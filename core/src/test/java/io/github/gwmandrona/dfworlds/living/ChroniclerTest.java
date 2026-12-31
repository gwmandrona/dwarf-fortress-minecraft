package io.github.gwmandrona.dfworlds.living;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.beast.Forms;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.story.*;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.ui.Borders;
import io.github.gwmandrona.dfworlds.ui.Territory;
import io.github.gwmandrona.dfworlds.story.Names;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Lets the built-in sample world live on for a long time. */
class ChroniclerTest {
	private static DfWorld sample;

	@BeforeAll
	static void load(@TempDir Path empty) {
		sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
	}

	private static List<HistoricalEvent> live(Chronicler chronicler, int years, Shield shield) {
		List<HistoricalEvent> log = new ArrayList<>();
		for (int season = 0; season < years * 4; season++) log.addAll(chronicler.pass(shield, List.of()));
		return log;
	}

	private static long living(History history) {
		return history.world().sites().stream().filter(s -> Present.capacity(s) > 40 && SiteFate.of(history, s).kind() == SiteFate.Kind.STANDING).count();
	}

	@Test
	void forgottenBeastsAndTitansTakeLairsNowAndThen() {
		int came = 0;
		for (long seed = 1; seed <= 4; seed++) {
			Chronicler chronicler = new Chronicler(sample, List.of(), seed), still = new Chronicler(sample, List.of(), seed);
			still.stir(null);
			long before = abroad(chronicler);
			for (int year = 0; year < 40; year++) {
				for (HistoricalEvent event : live(chronicler, 1, Shield.NONE)) {
					if (!event.isType(Events.MOVED) || !History.text(event, "reason").equals("lair")) continue;
					HistoricalFigure beast = chronicler.present().figure(History.id(event, "hfid"));
					if (!Forms.isUnique(beast.race())) continue;
					came++;
					assertTrue(new Teller(chronicler.history()).tell(event).orElse("").contains("made its lair in"), beast.name());
				}
				live(still, 1, Shield.NONE);
				assertTrue(abroad(chronicler) <= Math.max(before, 4), "Too many at once");
			}
			assertTrue(abroad(still) <= before, "They came although nobody wants them");
		}
		assertTrue(came >= 4 && came <= 80, came + " in 160 years");
	}

	private static long abroad(Chronicler chronicler) { return chronicler.loneBeasts().stream().filter(b -> Forms.isUnique(b.race())).count(); }

	@Test
	void aWorldNeitherDiesOutNorFreezes() {
		for (long seed = 1; seed <= 5; seed++) {
			Chronicler chronicler = new Chronicler(sample, List.of(), seed);
			long before = living(chronicler.history());
			Set<Integer> peoples = holders(chronicler);
			boolean wasQuiet = false;
			for (int century = 1; century <= 4; century++) {
				long lowest = Long.MAX_VALUE;
				Map<String, Long> counts = new TreeMap<>();
				for (int quarter = 0; quarter < 4; quarter++) {
					List<HistoricalEvent> log = live(chronicler, 25, Shield.NONE);
					log.forEach(e -> counts.merge(e.type() + (e.type().equals("hf died") ? " " + e.fields().get("cause") : ""), 1L, Long::sum));
					lowest = Math.min(lowest, living(chronicler.history()));
					// About one stretch of 25 years in a thousand is as quiet as this, but never two in a row.
					boolean quiet = log.stream().noneMatch(e -> e.type().equals(Events.APPOINTED));
					assertFalse(quiet && wasQuiet, "Nobody rose to power in 50 years");
					wasQuiet = quiet;
				}
				System.out.println("Seed " + seed + ", century " + century + ": at least " + lowest + " of " + before + " towns, " + counts);
				assertTrue(lowest * 2 >= before, "Only " + lowest + " of " + before + " towns are left");
				assertTrue(counts.getOrDefault(Events.ATTACKED, 0L) >= 5, "Too peaceful: " + counts);
				assertTrue(counts.getOrDefault(Events.BEAST_ATTACKED, 0L) >= 5, "No beasts: " + counts);
				assertEquals(peoples, holders(chronicler), "A people has no home left");
				long told = counts.entrySet().stream().filter(e -> !e.getKey().startsWith(Events.HIDDEN)).mapToLong(Map.Entry::getValue).sum();
				// Two and a half thousand on average, of which guilds are one in seven. The busiest of these 20 centuries had 3275.
				assertTrue(told < 3300, "Too much happens: " + counts);
			}
			History history = chronicler.history();
			QuestMaker quests = new QuestMaker(history, new Residents(history));
			assertFalse(quests.open(List.of()).isEmpty(), "Nothing left to do");
			assertTrue(quests.open(List.of()).stream().allMatch(q -> history.figure(q.giverId()).orElseThrow().isAlive()));
		}
	}

	private static Set<Integer> holders(Chronicler chronicler) {
		return chronicler.present().sites().stream().map(chronicler.present()::holderOf).filter(id -> id >= 0).collect(Collectors.toCollection(TreeSet::new));
	}

	@Test
	void aSavedWorldGoesOnAsIfItHadNeverStopped() {
		Chronicler straight = new Chronicler(sample, List.of(), 7);
		List<HistoricalEvent> all = live(straight, 40, Shield.NONE);
		Chronicler first = new Chronicler(sample, List.of(), 7);
		List<HistoricalEvent> log = new ArrayList<>(live(first, 13, Shield.NONE));
		Chronicler resumed = new Chronicler(sample, log, 7);
		log.addAll(live(resumed, 27, Shield.NONE));
		assertEquals(all.stream().map(Object::toString).toList(), log.stream().map(Object::toString).toList());
		assertEquals(straight.history().world().figures().toString(), resumed.history().world().figures().toString());
		assertEquals(sample.currentYear() + 40, resumed.present().year());
		assertEquals(all.size(), all.stream().map(HistoricalEvent::id).distinct().count());
		assertTrue(all.stream().allMatch(e -> sample.event(e.id()) == null), "An id from the export was used again");
	}

	@Test
	void whatAPlayerCaresAboutIsLeftAlone() {
		History before = new History(sample);
		Set<Integer> beasts = sample.figures().stream().filter(f -> f.isAlive() && Beasts.isBeast(f)).map(HistoricalFigure::id).collect(Collectors.toSet());
		Set<Integer> people = sample.figures().stream().filter(f -> f.isAlive() && f.race().equals("HUMAN")).limit(5).map(HistoricalFigure::id).collect(Collectors.toSet());
		Set<Integer> towns = sample.sites().stream().filter(s -> SiteFate.of(before, s).kind() == SiteFate.Kind.STANDING).limit(6).map(Site::id).collect(Collectors.toSet());
		Set<Integer> artifacts = sample.artifacts().stream().filter(a -> a.holderId() < 0).map(Artifact::id).collect(Collectors.toSet());
		Set<Integer> figures = new HashSet<>(beasts);
		figures.addAll(people);
		Chronicler chronicler = new Chronicler(sample, List.of(), 3);
		live(chronicler, 200, new Shield(towns, figures, artifacts));
		DfWorld after = chronicler.history().world();
		assertTrue(figures.stream().allMatch(id -> after.figure(id).isAlive()));
		assertTrue(towns.stream().allMatch(id -> after.site(id).ownerId() == sample.site(id).ownerId()));
		assertTrue(artifacts.stream().allMatch(id -> after.artifact(id).equals(sample.artifact(id))));
	}

	@Test
	void deedsOfPlayersCountAndTheDeadStayDead() {
		HistoricalFigure dragon = sample.figures().stream().filter(f -> f.race().equals("DRAGON")).findFirst().orElseThrow();
		HistoricalFigure ruler = sample.entities().stream().filter(e -> e.type().equals("civilization") && e.race().equals("DWARF")).findFirst()
			.map(e -> sample.figure(e.assignments().getFirst().figureId())).orElseThrow();
		Site ruin = sample.sites().stream().filter(s -> SiteFate.of(new History(sample), s).kind().ruined()).findFirst().orElseThrow();
		Chronicler chronicler = new Chronicler(sample, List.of(), 3);
		chronicler.pass(Shield.NONE, List.of(new Deed(Deed.Kind.SLEW, dragon.id(), -1, 125, "Alex"), new Deed(Deed.Kind.SLEW, ruler.id(), 1, 125, "Alex"),
			new Deed(Deed.Kind.RECLAIMED, ruin.id(), ruin.id(), 125, "Alex")));
		DfWorld after = chronicler.history().world();
		assertFalse(after.figure(dragon.id()).isAlive());
		assertEquals(SiteFate.Kind.STANDING, SiteFate.of(chronicler.history(), after.site(ruin.id())).kind());
		Entity realm = after.entities().stream().filter(e -> e.type().equals("civilization") && e.race().equals("DWARF")).findFirst().orElseThrow();
		int heir = realm.assignments().getFirst().figureId();
		assertTrue(heir >= 0 && heir != ruler.id() && after.figure(heir).isAlive(), "No new ruler");
		live(chronicler, 100, Shield.NONE);
		assertEquals(125, chronicler.history().world().figure(dragon.id()).deathYear());
	}

	@Test
	void aPlayersFortressLivesOnlyByItsSettlers() {
		Entity dwarves = sample.entities().stream().filter(e -> e.type().equals("civilization") && e.race().equals("DWARF")).findFirst().orElseThrow();
		Chronicler chronicler = new Chronicler(sample, List.of(), 5);
		List<HistoricalEvent> log = new ArrayList<>(chronicler.found("Hammerhold", dwarves.id(), -300, 70, 411, "Alex", Shield.NONE, List.of()));
		int id = log.getLast().fields().getInt("site_id");
		assertNull(sample.site(id));
		Site site = chronicler.history().world().site(id);
		var area = io.github.gwmandrona.dfworlds.geo.WorldScale.of(sample).areaOf(site);
		assertTrue(area.minX() < -340 && area.maxX() > -260 && area.minZ() < 370 && area.maxZ() > 450, area.toString());
		assertEquals("In the year " + sample.currentYear() + ", Alex founded Hammerhold.", new Teller(chronicler.history()).tell(log.getLast()).orElseThrow());

		log.addAll(chronicler.settle(id, 7, Shield.NONE, List.of()));
		List<HistoricalFigure> settlers = new Residents(chronicler.history()).of(id);
		assertEquals(7, settlers.size());
		assertEquals(7, chronicler.present().people(id));
		assertTrue(settlers.stream().allMatch(f -> f.race().equals("DWARF") && !f.name().isBlank()), settlers.toString());
		assertTrue(settlers.stream().map(HistoricalFigure::name).distinct().count() > 4);

		Shield cared = new Shield(Set.of(id), settlers.stream().map(HistoricalFigure::id).collect(Collectors.toSet()), Set.of(), Set.of(id));
		int sieges = 0, seasons = 160;
		for (int season = 0; season < seasons; season++) {
			log.addAll(chronicler.pass(cared, List.of()));
			Raid raid = chronicler.raid().orElse(null);
			if (raid == null) continue;
			sieges++;
			assertEquals(id, raid.siteId());
			assertTrue(raid.size() <= 5, "Too many for seven people: " + raid);
			log.addAll(chronicler.conclude(raid, season % 2 == 0, "Alex", cared, List.of()));
		}
		assertTrue(sieges > seasons / 10 && sieges < seasons / 2, sieges + " sieges");
		assertEquals(7, chronicler.present().people(id), "Someone turned up or vanished by chance");
		assertEquals(dwarves.id(), chronicler.history().world().site(id).ownerId());

		int leaver = settlers.getLast().id();
		log.addAll(chronicler.leave(leaver, cared, List.of()));
		assertEquals(6, chronicler.present().people(id));
		assertNotEquals(id, chronicler.history().homeOf(chronicler.history().world().figure(leaver)).orElseThrow().id());

		Chronicler resumed = new Chronicler(sample, log, 5);
		assertEquals(chronicler.history().world().sites().toString(), resumed.history().world().sites().toString());
		assertEquals(chronicler.history().world().figures().toString(), resumed.history().world().figures().toString());
		assertEquals(5, Chronicler.placeNames(5, new Random(1)).size());
	}

	@Test
	void theStrengthOfRaidsDecidesHowOftenTheyCome() {
		Site town = sample.sites().stream().filter(s -> s.type().equals("fortress") && s.ownerId() >= 0).findFirst().orElseThrow();
		Shield watching = new Shield(Set.of(), Set.of(), Set.of(), Set.of(town.id()));
		int[] raids = new int[Strength.values().length];
		for (Strength strength : Strength.values()) {
			for (long seed = 11; seed <= 13; seed++) {
				Chronicler chronicler = new Chronicler(sample, List.of(), seed);
				for (int season = 0; season < 400; season++) {
					chronicler.pass(watching, List.of(), strength);
					if (chronicler.raid().isPresent()) raids[strength.ordinal()]++;
				}
			}
		}
		assertTrue(raids[0] > 0 && raids[0] < raids[1] && raids[1] < raids[2], Arrays.toString(raids));
	}

	@Test
	void raidsComeToWatchedTownsAndEndTheWayTheyWereFought() {
		Site town = sample.sites().stream().filter(s -> s.type().equals("fortress") && s.ownerId() >= 0).findFirst().orElseThrow();
		Shield watching = new Shield(Set.of(), Set.of(), Set.of(), Set.of(town.id()));
		int armies = 0, beasts = 0;
		// Three worlds together, because in a single one the beasts nearby can die early.
		for (long seed = 11; seed <= 13; seed++) {
			Chronicler chronicler = new Chronicler(sample, List.of(), seed);
			List<HistoricalEvent> log = new ArrayList<>();
			for (int season = 0; season < 400; season++) {
				List<HistoricalEvent> passed = chronicler.pass(watching, List.of());
				log.addAll(passed);
				assertTrue(passed.stream().noneMatch(e -> e.type().equals(Events.ATTACKED) && e.fields().getInt("site_id") == town.id()), "Decided by chance");
				Raid raid = chronicler.raid().orElse(null);
				if (raid == null) continue;
				if (raid.isBeast()) beasts++; else armies++;
				boolean held = season % 2 == 0;
				Shield promised = new Shield(Set.of(town.id()), Set.of(), Set.of(), Set.of(town.id()));
				List<HistoricalEvent> fought = chronicler.conclude(raid, held, "Alex", promised, List.of());
				log.addAll(fought);
				String told = new Teller(chronicler.history()).tell(fought.getFirst()).orElseThrow();
				assertEquals(held, told.contains("Alex helped to drive them off"), told);
				assertTrue(fought.stream().noneMatch(e -> List.of(Events.SEIZED, Events.DESTROYED).contains(e.type())), "A promised town fell");
			}
			assertEquals(chronicler.history().world().figures().toString(), new Chronicler(sample, log, seed).history().world().figures().toString());
		}
		System.out.println("Raids in three times 100 years: " + armies + " armies, " + beasts + " beasts");
		assertTrue(armies >= 9 && beasts >= 9 && armies + beasts < 450, armies + " armies and " + beasts + " beasts");
	}

	@Test
	void rulersFetchStolenArtifactsAndConquerorsMoveIn() {
		int fetched = 0, wars = 0, conquests = 0;
		for (long seed = 1; seed <= 4; seed++) {
			Chronicler chronicler = new Chronicler(sample, List.of(), seed);
			for (int season = 0; season < 800; season++) {
				List<HistoricalEvent> passed = chronicler.pass(Shield.NONE, List.of());
				DfWorld now = chronicler.history().world();
				for (HistoricalEvent e : passed) {
					String told = new Teller(chronicler.history()).tell(e).orElse("");
					if (e.isType(Events.RECOVERED)) {
						fetched++;
						assertTrue(told.contains(" recovered ") && told.contains(" for "), told);
						Artifact artifact = now.artifact(e.fields().getInt("artifact_id"));
						assertTrue(artifact.holderId() < 0 || now.figure(artifact.holderId()) != null, "Lost on the way home");
					}
					if (e.isType(Events.WAR) && e.fields().get("reason").equals("RECOVER")) {
						wars++;
						assertTrue(told.contains(" over "), told);
					}
					if (e.isType(Events.SEIZED)) {
						conquests++;
						Borders borders = new Territory(chronicler.history()).knownBy(Set.of(e.fields().getInt("site_id")));
						// It can be destroyed in the same season.
						boolean stands = SiteFate.of(chronicler.history(), now.site(e.fields().getInt("site_id"))).kind() == SiteFate.Kind.STANDING;
						assertEquals(stands ? List.of(Names.title(now.entity(e.fields().getInt("attacker_civ_id")).name())) : List.of(),
							borders.realms().stream().map(Borders.Realm::name).toList(), "The map does not show the conquest");
					}
					if (e.isType(Events.GOVERNOR)) {
						assertTrue(told.contains(" was made ruler of "), told);
						// Whoever opened the gates lives there already.
						if (passed.stream().noneMatch(m -> m.fields().getInt(Events.TRAITOR) == e.fields().getInt("new_leader_hfid"))) assertEquals(e.fields().getInt("site_id"), passed.stream().filter(m -> m.isType(Events.MOVED)
							&& m.fields().getInt("hfid") == e.fields().getInt("new_leader_hfid")).findFirst().orElseThrow().fields().getInt("site_id"));
					}
				}
			}
		}
		System.out.println("In 800 years: " + fetched + " artifacts fetched, " + wars + " wars over one, " + conquests + " conquests");
		assertTrue(fetched >= 3 && wars >= 1 && conquests >= 4, fetched + " fetched, " + wars + " wars, " + conquests + " conquests");
	}
}
