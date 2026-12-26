package io.github.gwmandrona.dfworlds.living;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.market.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.season.Climate;
import io.github.gwmandrona.dfworlds.story.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Towns of the built-in sample world run short of things, and get over it. */
class MarketsTest {
	private static DfWorld sample;

	@BeforeAll
	static void load(@TempDir Path empty) { sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE); }

	private static List<Site> trading(Chronicler chronicler) {
		return chronicler.present().sites().stream().filter(chronicler.markets()::trades).toList();
	}

	private static Shortage shortageAt(Chronicler chronicler, int town) { return chronicler.present().shortages().get(town); }

	/** A town that ran short in a way that this test needs. */
	private static Shortage run(Chronicler chronicler, java.util.function.Predicate<Shortage> wanted) {
		for (int season = 0; season < 2000; season++) {
			Optional<Shortage> found = chronicler.present().shortages().values().stream().filter(wanted).findFirst();
			if (found.isPresent()) return found.get();
			chronicler.pass(Shield.NONE, List.of());
		}
		return fail("Never happened");
	}

	@Test
	void townsRunShortForManyReasonsAndRecover() {
		Map<String, Integer> causes = new TreeMap<>(), ends = new TreeMap<>(), others = new TreeMap<>();
		double most = 0, sum = 0;
		int seasons = 0;
		for (long seed = 1; seed <= 6; seed++) {
			Chronicler chronicler = new Chronicler(sample, List.of(), seed);
			List<HistoricalEvent> all = new ArrayList<>();
			for (int season = 0; season < 400; season++) {
				List<HistoricalEvent> events = chronicler.pass(Shield.NONE, List.of());
				all.addAll(events);
				for (HistoricalEvent e : events) {
					Map<String, Integer> count = e.isType(Events.SHORTAGE) ? causes : e.isType(Events.RELIEVED) ? ends : others;
					String kind = e.isType(Events.SHORTAGE) ? e.fields().get("cause") : e.isType(Events.RELIEVED) ? e.fields().get("how")
						: e.isType(Events.PLENTY) ? "plenty of " + e.fields().get("ware") : e.isType(Events.WAR) ? "war" + (e.fields().get("reason").equals("HUNGER") ? " for food" : "")
						: e.isType(Events.SHRANK) && e.fields().get("cause").equals(Events.SHORTAGE) ? "left hungry" : "";
					if (kind.isEmpty()) continue;
					String told = new Teller(chronicler.history()).tell(e).orElseThrow();
					assertFalse(told.contains("unknown") || told.contains("  ") || told.contains("null"), told);
					if (count.merge(kind, 1, Integer::sum) == 1) System.out.println(told);
				}
				for (Shortage s : chronicler.present().shortages().values()) {
					assertTrue(s.left() > 0 && s.left() <= s.need());
					String why = Want.why(chronicler.history(), s) + Want.hearsay(chronicler.history(), s) + Want.inShort(s) + Want.grumble(s);
					assertFalse(why.contains("unknown") || why.contains("null") || why.contains("nobody names"), why);
				}
				double share = chronicler.present().shortages().size() / (double) trading(chronicler).size();
				most = Math.max(most, share);
				sum += share;
				seasons++;
			}
			// What is saved gives the same shortages again.
			assertEquals(chronicler.present().shortages(), new Present(sample, all).shortages());
			assertEquals(chronicler.present().plenties(), new Present(sample, all).plenties());
		}
		System.out.printf("Causes %s, ends %s, others %s. On average %.1f%% of towns are short, at most %.0f%%%n", causes, ends, others, 100 * sum / seasons, 100 * most);
		for (Cause cause : Cause.values()) assertTrue(causes.getOrDefault(cause.name(), 0) > 0, "Never by " + cause + ": " + causes);
		for (String how : List.of("harvest", "mine", "traders", "spoils", "thaw")) assertTrue(ends.getOrDefault(how, 0) > 0, "Never ends by " + how + ": " + ends);
		for (String what : List.of("plenty of FOOD", "plenty of METAL", "war for food", "left hungry")) assertTrue(others.getOrDefault(what, 0) > 0, "Never " + what + ": " + others);
		assertTrue(sum / seasons > 0.02 && sum / seasons < 0.15, "Too rare or too common");
	}

	@Test
	void playersEndAShortage() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 3);
		Shortage hungry = run(chronicler, s -> s.ware() == Ware.FOOD && !s.hasCamp());
		assertTrue(chronicler.bring(hungry.siteId(), hungry.left() - 1, "Urist", Shield.NONE, List.of()).stream().noneMatch(e -> e.isType(Events.RELIEVED)));
		assertEquals(1, shortageAt(chronicler, hungry.siteId()).left());
		HistoricalEvent end = chronicler.bring(hungry.siteId(), 5, "Urist", Shield.NONE, List.of()).stream().filter(e -> e.isType(Events.RELIEVED)).findFirst().orElseThrow();
		assertTrue(new Teller(chronicler.history()).tell(end).orElseThrow().contains("Urist brought food to "));
		assertTrue(News.isBig(chronicler.history(), end));
		assertNull(shortageAt(chronicler, hungry.siteId()));

		Shortage blocked = run(chronicler, Shortage::hasCamp);
		assertTrue(chronicler.clearRoad(-1, "Urist", Shield.NONE, List.of()).isEmpty());
		List<HistoricalEvent> free = chronicler.clearRoad(blocked.chief(), "Urist", Shield.NONE, List.of());
		assertTrue(new Teller(chronicler.history()).tell(free.getLast()).orElseThrow().contains("Urist drove the bandits off the road to "));

		Shortage mine = run(chronicler, Shortage::isOwnMine);
		long waiting = chronicler.present().shortages().values().stream().filter(s -> s.cause() == Cause.MINE && s.culprit() == mine.siteId()).count();
		assertEquals(waiting, chronicler.prop(mine.siteId(), "Urist", Shield.NONE, List.of()).stream().filter(e -> e.isType(Events.RELIEVED)).count());

		Shortage dry = run(chronicler, s -> true);
		int caravans = 0;
		for (; shortageAt(chronicler, dry.siteId()) != null; caravans++) chronicler.arrive(dry.siteId(), Shield.NONE, List.of());
		assertTrue(caravans <= 4 && caravans > 0, caravans + " caravans");
	}

	@Test
	void aRoadIsFreeOnceTheirLeaderIsDead() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 5);
		Shortage blocked = run(chronicler, Shortage::hasCamp);
		// Someone promised to help, so it lasts for as long as it takes.
		Shield promised = new Shield(Set.of(blocked.siteId(), blocked.culprit()), Set.of(blocked.chief()), Set.of());
		for (int season = 0; season < 40; season++) chronicler.pass(promised, List.of());
		assertEquals(blocked, shortageAt(chronicler, blocked.siteId()));
		List<HistoricalEvent> after = chronicler.pass(promised, List.of(new Deed(Deed.Kind.SLEW, blocked.chief(), blocked.culprit(), chronicler.present().year(), "Urist")));
		assertTrue(after.stream().anyMatch(e -> e.isType(Events.RELIEVED) && History.id(e, History.SITE) == blocked.siteId()));
		// Something else can befall them in the same season.
		assertNotEquals(blocked, shortageAt(chronicler, blocked.siteId()));
	}

	@Test
	void lostCaravansAndBurnedStoresAreFelt() {
		int once = 0;
		for (long seed = 1; seed <= 20; seed++) {
			Chronicler chronicler = new Chronicler(sample, List.of(), seed);
			List<Site> towns = trading(chronicler);
			int from = towns.get(0).id(), to = towns.get(1).id();
			chronicler.loseCaravan(from, to, "animals", -1, -1, "", Shield.NONE, List.of());
			if (shortageAt(chronicler, to) != null) once++;
			chronicler.loseCaravan(from, to, "animals", -1, -1, "", Shield.NONE, List.of());
			assertEquals(Cause.ROAD, shortageAt(chronicler, to).cause());
			assertFalse(shortageAt(chronicler, to).hasCamp());
		}
		assertTrue(once > 1 && once < 15, once + " of 20");
	}

	@Test
	void nothingIsShortIfPlayersDoNotWantIt() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 3);
		run(chronicler, s -> true);
		chronicler.trade(false);
		for (int season = 0; season < 100; season++) {
			assertTrue(chronicler.pass(Shield.NONE, List.of()).stream().noneMatch(e -> e.isType(Events.SHORTAGE) || e.isType(Events.PLENTY)));
			assertTrue(chronicler.present().shortages().isEmpty() && chronicler.present().plenties().isEmpty());
		}
	}

	@Test
	void hardWintersEndInSpring() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 3);
		Shortage frozen = run(chronicler, s -> s.cause() == Cause.WINTER);
		Coord at = chronicler.present().site(frozen.siteId()).coord();
		assertTrue(Climate.isHard(3, chronicler.present().year(), at.x(), at.y()));
		assertEquals(3, chronicler.present().season());
		chronicler.pass(Shield.NONE, List.of());
		assertNull(shortageAt(chronicler, frozen.siteId()));

		Chronicler mild = new Chronicler(sample, List.of(), 3);
		mild.winters(false);
		for (int season = 0; season < 400; season++) {
			mild.pass(Shield.NONE, List.of());
			assertTrue(mild.present().shortages().values().stream().noneMatch(s -> s.cause() == Cause.WINTER));
		}
	}

	@Test
	void waresAreKnownByTheirItems() {
		assertEquals(Optional.of(Ware.FOOD), Ware.of("minecraft:bread", true));
		assertEquals(Optional.of(Ware.FOOD), Ware.of("wheat", false));
		assertEquals(Optional.of(Ware.METAL), Ware.of("dfworlds:steel_ingot", false));
		assertEquals(Optional.of(Ware.METAL), Ware.of("minecraft:iron_sword", false));
		assertEquals(Optional.empty(), Ware.of("minecraft:white_wool", false));
	}
}
