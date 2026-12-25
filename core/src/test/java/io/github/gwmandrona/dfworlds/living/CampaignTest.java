package io.github.gwmandrona.dfworlds.living;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Armies between the moment they set out and whatever comes of it. */
class CampaignTest {
	private static DfWorld sample;

	@BeforeAll
	static void load(@TempDir Path empty) {
		sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
	}

	private static Chronicler world(long seed) { return new Chronicler(sample, List.of(), seed); }

	private static Set<Integer> everywhere() { return sample.sites().stream().map(Site::id).collect(Collectors.toSet()); }

	private static Shield keeping(Campaign campaign) { return new Shield(Set.of(), Set.of(), Set.of(), Set.of(), Set.of(campaign.id())); }

	/** An army that has just set out. */
	private static Campaign muster(Chronicler chronicler, boolean met) {
		chronicler.muster(everywhere(), met, Shield.NONE, List.of());
		return chronicler.present().campaigns().stream().reduce((a, b) -> b).orElseThrow();
	}

	private static HistoricalEvent only(List<HistoricalEvent> events, String type) {
		return events.stream().filter(e -> e.isType(type)).reduce((a, b) -> { throw new AssertionError("Twice: " + a + b); }).orElseThrow(() -> new AssertionError(type + " is not in " + events));
	}

	private static String told(Chronicler chronicler, HistoricalEvent event) { return new Teller(chronicler.history()).tell(event).orElseThrow(); }

	@Test
	void everyArmyComesToSomething() {
		Chronicler chronicler = world(4);
		List<HistoricalEvent> log = new ArrayList<>();
		Set<Integer> before = Set.of();
		int marches = 0;
		for (int season = 0; season < 400; season++) {
			log.addAll(chronicler.pass(Shield.NONE, List.of()));
			Set<Integer> now = new HashSet<>();
			for (Campaign campaign : chronicler.present().campaigns()) {
				assertTrue(now.add(campaign.id()));
				assertTrue(chronicler.present().wars().stream().anyMatch(w -> campaign.isBetween(w.aggressorId(), w.defenderId())), "It marches in peace: " + campaign);
				assertTrue(campaign.size() > 0 && campaign.size() == campaign.mustered());
			}
			assertTrue(Collections.disjoint(before, now), "An army was on the road for more than a season");
			before = now;
			marches += now.size();
		}
		assertTrue(marches > 20, "Only " + marches + " armies in a century");
		log.stream().filter(e -> List.of(Events.MARCHED, Events.BATTLE, Events.TURNED_BACK).contains(e.type())).forEach(e -> {
			String words = told(chronicler, e);
			assertFalse(words.contains("someone forgotten") || words.contains("an unknown"), words);
		});
		// Read back from the log, the same armies are on the road.
		assertEquals(List.copyOf(chronicler.present().campaigns()), List.copyOf(new Chronicler(sample, log, 4).present().campaigns()));
	}

	@Test
	void whatAPlayerWatchesWaitsForThem() {
		Chronicler chronicler = world(4);
		Campaign campaign = muster(chronicler, true);
		assertTrue(campaign.fieldSize() > 0);
		Shield shield = new Shield(Set.of(campaign.targetId()), Set.of(), Set.of(), Set.of(), Set.of(campaign.id()));
		for (int season = 0; season < 3; season++) {
			boolean peace = chronicler.pass(shield, List.of()).stream().anyMatch(e -> e.isType(Events.PEACE) && campaign.isBetween(e.fields().getInt("source"), e.fields().getInt("destination")));
			if (peace) return;
			assertEquals(campaign, chronicler.present().campaign(campaign.id()));
		}
	}

	@Test
	void theBattleThatAPlayerSawIsTheOneInTheBooks() {
		Chronicler chronicler = world(4);
		Campaign campaign = muster(chronicler, true);
		List<HistoricalEvent> events = chronicler.fought(new Campaign.Report(campaign.id(), campaign.size() / 2, 3, 100), true, "Alex", "", keeping(campaign), List.of());
		String words = told(chronicler, only(events, Events.BATTLE));
		assertTrue(words.contains("beat the army of") && words.endsWith("and Alex fought beside them."), words);
		Campaign left = chronicler.present().campaign(campaign.id());
		assertEquals(campaign.size() / 2, left.size());
		assertEquals(0, left.fieldSize());
		events = chronicler.storm(left.report(), keeping(campaign), List.of());
		only(events, Events.ATTACKED);
		assertTrue(chronicler.present().campaigns().isEmpty());
	}

	@Test
	void aLostBattleEndsTheMarch() {
		Chronicler chronicler = world(4);
		Campaign campaign = muster(chronicler, true);
		int people = chronicler.present().people(campaign.originId());
		List<HistoricalEvent> events = chronicler.fought(new Campaign.Report(campaign.id(), 1, campaign.fieldSize(), 100), false, "", "Alex", keeping(campaign), List.of());
		assertTrue(told(chronicler, only(events, Events.BATTLE)).endsWith("and Alex fought beside them."));
		assertTrue(chronicler.present().campaigns().isEmpty());
		assertTrue(chronicler.present().people(campaign.originId()) < people, "Nobody fell");
	}

	@Test
	void aScatteredArmyGoesHome() {
		Chronicler chronicler = world(4);
		Campaign campaign = muster(chronicler, false);
		HistoricalEvent event = only(chronicler.turnBack(campaign.id(), "Alex", keeping(campaign), List.of()), Events.TURNED_BACK);
		assertTrue(told(chronicler, event).contains("Alex scattered the army of"), told(chronicler, event));
		assertTrue(chronicler.present().campaigns().isEmpty());
		assertTrue(chronicler.turnBack(campaign.id(), "Alex", Shield.NONE, List.of()).isEmpty(), "It cannot do so twice");
	}

	@Test
	void chanceNeverTakesATownThatIsSafe() {
		for (long seed = 1; seed <= 20; seed++) {
			Chronicler chronicler = world(seed);
			Campaign campaign = muster(chronicler, false);
			Shield shield = new Shield(Set.of(campaign.targetId()), Set.of(), Set.of());
			List<HistoricalEvent> events = chronicler.storm(new Campaign.Report(campaign.id(), 10_000, 0, 150), shield, List.of());
			only(events, Events.TURNED_BACK);
			assertEquals(campaign.defenderId(), chronicler.present().holderOf(chronicler.present().site(campaign.targetId())));
		}
	}

	@Test
	void numbersAndScoutsMatter() {
		int strong = 0, weak = 0, scouted = 0, foreseen = 0;
		for (long seed = 1; seed <= 60; seed++) {
			if (winsField(seed, 400, 100, 100)) strong++;
			if (winsField(seed, 50, 100, 100)) weak++;
			if (winsField(seed, 100, 100, 150)) scouted++;
			if (winsField(seed, 100, 100, 50)) foreseen++;
		}
		assertTrue(strong > 50 && weak < 10, strong + ", " + weak);
		assertTrue(scouted > foreseen + 15, scouted + ", " + foreseen);
	}

	private static boolean winsField(long seed, int size, int field, int edge) {
		Chronicler chronicler = world(seed);
		Campaign campaign = muster(chronicler, true);
		return only(chronicler.meet(new Campaign.Report(campaign.id(), size, field, edge), keeping(campaign), List.of()), Events.BATTLE).fields().get("won").equals("true");
	}

	@Test
	void anArmyThatEndsInARaidIsDone() {
		Chronicler chronicler = world(4);
		Campaign campaign = muster(chronicler, false);
		Raid raid = new Raid(campaign.targetId(), campaign.attackerId(), campaign.defenderId(), campaign.generalId(), 8, campaign.id());
		assertEquals(campaign.id(), raid.of(5).campaign());
		HistoricalEvent event = only(chronicler.conclude(raid, false, "", "Alex", keeping(campaign), List.of()), Events.ATTACKED);
		assertTrue(told(chronicler, event).contains("with Alex in their ranks"), told(chronicler, event));
		assertTrue(chronicler.present().campaigns().isEmpty());
	}
}
