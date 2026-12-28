package io.github.gwmandrona.dfworlds.living;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.night.*;
import io.github.gwmandrona.dfworlds.plot.Crime;
import io.github.gwmandrona.dfworlds.story.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Lets night trolls live on in the sample world, which has none to begin with, and in a real one, which has. */
class TrollsTest {
	/** In the real world, a gloom troll holds an animal trainer. */
	private static final int CAPTIVE = 3455, CAPTOR = 3014;
	private static DfWorld sample, realms;

	@BeforeAll
	static void load(@TempDir Path empty) {
		ExportLibrary library = new ExportLibrary(empty);
		sample = library.load(ExportLibrary.SAMPLE);
		realms = library.load("built-in/realms_of_soul");
	}

	private static List<HistoricalEvent> live(Chronicler chronicler, int seasons) {
		List<HistoricalEvent> log = new ArrayList<>();
		for (int i = 0; i < seasons; i++) log.addAll(chronicler.pass(Shield.NONE, List.of()));
		return log;
	}

	private static long count(List<HistoricalEvent> log, String type) { return log.stream().filter(e -> e.isType(type)).count(); }

	@Test
	void trollsComeToAWorldWithoutAnyAndTakePeople() {
		int taken = 0, turned = 0;
		for (long seed = 1; seed <= 4; seed++) {
			Chronicler chronicler = new Chronicler(sample, List.of(), seed);
			List<HistoricalEvent> log = live(chronicler, 100);
			Teller teller = new Teller(chronicler.history());
			for (HistoricalEvent event : log) {
				if (event.isType(Events.ABDUCTED) && !event.fields().has(Crime.VILLAIN)) {
					taken++;
					assertTrue(teller.tell(event).orElseThrow().contains(" carried off "), teller.tell(event).orElse(""));
				}
				if (!event.isType(Events.CHANGED)) continue;
				turned++;
				HistoricalFigure changed = chronicler.present().figure(event.fields().getInt("changee_hfid")), maker = chronicler.present().figure(event.fields().getInt("changer_hfid"));
				assertTrue(chronicler.trolls().isTroll(changed) && Beasts.isBeast(changed), changed.race());
				assertEquals("night troll", Names.race(changed));
				assertTrue(maker.figureLinks().stream().anyMatch(l -> l.type().equals("spouse") && l.figureId() == changed.id()), "They are no couple");
				assertFalse(changed.fields().has(History.CAPTIVE));
			}
			long trolls = chronicler.present().toWorld().figures().stream().filter(f -> f.isAlive() && chronicler.trolls().isTroll(f)).count();
			assertTrue(trolls <= 24, trolls + " trolls after 25 years");
			// Applying the same events again gives the same world.
			Present again = new Present(sample, log);
			for (HistoricalFigure f : chronicler.present().toWorld().figures()) assertEquals(f.toString(), again.figure(f.id()).toString());
		}
		assertTrue(taken >= 4 && taken <= 80, taken + " people taken in 100 years");
		assertTrue(turned >= 1 && turned <= taken, turned + " people turned in 100 years");
	}

	@Test
	void nobodyIsTakenIfPlayersDoNotWantIt() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 5);
		chronicler.haunt(null);
		List<HistoricalEvent> log = live(chronicler, 60);
		assertTrue(log.stream().noneMatch(e -> e.isType(Events.ABDUCTED) && !e.fields().has(Crime.VILLAIN) || e.isType(Events.CHANGED) || e.isType(Experiments.MADE)));
	}

	@Test
	void aCaptiveFromTheExportCanBeFreed() {
		Chronicler chronicler = new Chronicler(realms, List.of(), 1);
		HistoricalFigure captive = chronicler.history().world().figure(CAPTIVE);
		assertEquals(CAPTOR, Nightfolk.captorOf(captive));
		assertEquals(List.of(captive), Nightfolk.captivesOf(chronicler.history().world(), CAPTOR));
		assertEquals("gloom troll", Names.race(realms.figure(CAPTOR)));
		assertTrue(Beasts.isBeast(realms.figure(CAPTOR)));
		List<HistoricalEvent> log = chronicler.rescue(CAPTIVE, "Tester", Shield.NONE, List.of());
		assertEquals(1, count(log, Events.FREED));
		assertFalse(chronicler.history().world().figure(CAPTIVE).fields().has(History.CAPTIVE));
		Site home = chronicler.history().homeOf(chronicler.history().world().figure(CAPTIVE)).orElseThrow();
		assertTrue(chronicler.present().people(home.id()) > 0, "Nobody lives in " + home.name());
		String told = new Teller(chronicler.history()).tell(log.getFirst()).orElseThrow();
		assertTrue(told.contains("thanks to Tester") && told.contains("Gujeg"), told);
	}

	@Test
	void aCaptiveIsFreeOnceTheTrollIsDead() {
		Chronicler chronicler = new Chronicler(realms, List.of(), 1);
		List<HistoricalEvent> log = chronicler.note(Shield.NONE, List.of(new Deed(Deed.Kind.SLEW, CAPTOR, 351, 100, "Tester")));
		assertEquals("Tester", log.stream().filter(e -> e.isType(Events.FREED)).findFirst().orElseThrow().fields().get(Events.PLAYER));
	}

	@Test
	void theRealWorldKnowsItsTrollsAndExperiments() {
		assertEquals(11, Nightfolk.trollsOf(realms).size());
		History history = new History(realms);
		Experiments experiments = new Experiments(history);
		assertTrue(experiments.haunts().size() >= 8, experiments.haunts().size() + " places");
		List<String> names = Experiments.kindsOf(realms, 2564).stream().map(Experiment::name).toList();
		assertTrue(names.contains("night's wolf") && names.contains("mistake of Ubbul") && !names.contains("demon of night"), names.toString());
		History made = new History(sample);
		assertFalse(new Experiments(made).haunts().isEmpty(), "No tower in the sample world");
		assertEquals(4, new Experiments(made).haunts().getFirst().kinds().size());
	}
}
