package io.github.gwmandrona.dfworlds.living;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.doom.*;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.genesis.Genesis;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.story.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Lets a great threat grow in the sample world, in a real one and in one that the mod made. */
class DoomsTest {
	private static DfWorld sample, realms, made;

	@BeforeAll
	static void load(@TempDir Path empty) {
		ExportLibrary library = new ExportLibrary(empty);
		sample = library.load(ExportLibrary.SAMPLE);
		realms = library.load("built-in/realms_of_soul");
		made = Genesis.make(5);
	}

	private static Chronicler writer(DfWorld world, long seed) {
		Chronicler writer = new Chronicler(world, List.of(), seed);
		writer.threaten(Strength.USUAL);
		return writer;
	}

	private static List<HistoricalEvent> live(Chronicler writer, int seasons) {
		List<HistoricalEvent> log = new ArrayList<>();
		for (int i = 0; i < seasons; i++) log.addAll(writer.pass(Shield.NONE, List.of()));
		return log;
	}

	private static List<HistoricalEvent> defy(Chronicler writer, Defiance.Kind kind, int target) { return writer.defy("Tosid", new Defiance(kind, target), Shield.NONE, List.of()); }

	@Test
	void everyWorldIsThreatenedAndStaysAliveWhenNobodyHelps() {
		Set<Origin> origins = EnumSet.noneOf(Origin.class);
		for (DfWorld world : List.of(sample, realms, made)) {
			for (long seed = 1; seed <= 3; seed++) {
				Chronicler writer = writer(world, seed);
				List<HistoricalEvent> log = live(writer, 20);
				Doom early = writer.present().doom();
				assertNotNull(early, "No threat after 20 seasons");
				assertTrue(early.stage() < 2 || !writer.present().doom().holds().isEmpty() || early.stage() == 2, "No footholds");
				assertTrue(early.stage() <= 3, "Too fast: " + early);
				log.addAll(live(writer, 60));
				Doom doom = writer.present().doom();
				origins.add(doom.origin());
				assertEquals(Doom.Fate.TRIUMPHANT, doom.fate(), doom.toString());
				int won = log.stream().filter(e -> e.isType(Events.DOOM_WON)).findFirst().orElseThrow().year() - world.currentYear();
					+ log.stream().filter(e -> e.isType(Events.DOOM_RAID)).count() + ", towns " + writer.present().population().size());
				assertTrue(writer.present().population().values().stream().filter(p -> p > 0).count() * 2 > new Present(world, List.of()).population().values().stream().filter(p -> p > 0).count(), "It emptied the world");
				Teller teller = new Teller(writer.history());
				log.stream().filter(e -> e.type().contains("doom") && !Events.isHidden(e)).forEach(e -> assertTrue(teller.tell(e).isPresent(), e.toString()));
				log.stream().filter(e -> e.isType(Events.DOOM_STAGE) && e.fields().getInt("stage") < 3).forEach(e -> assertFalse(teller.tell(e).orElseThrow().contains(writer.history().figureName(doom.figure())), "Too early to know"));
				assertEquals(doom, new Present(world, log).doom(), "The same events give another doom");
				log.addAll(live(writer, 4));
				assertEquals(doom.figure(), writer.present().doom().figure());
			}
		}
		assertTrue(origins.size() >= 3, "Always the same: " + origins);
	}

	@Test
	void nothingBeginsUnlessItIsTurnedOnAndTheRestOfHistoryStaysTheSame() {
		Chronicler without = new Chronicler(sample, List.of(), 3), with = writer(sample, 3);
		List<HistoricalEvent> quiet = live(without, 30);
		assertNull(without.present().doom());
		assertTrue(quiet.stream().noneMatch(e -> e.type().contains("doom")));
		// It has dice of its own: until it begins, everything goes as it would.
		List<HistoricalEvent> first = live(with, 4);
		assertEquals(quiet.subList(0, first.size()).stream().filter(e -> !Events.isHidden(e)).map(Object::toString).toList(), first.stream().filter(e -> !Events.isHidden(e)).map(Object::toString).toList());
	}

	@Test
	void whoeverFightsBackHoldsItUpAndIsRemembered() {
		for (Origin origin : Origin.values()) {
			Chronicler writer = writer(made, 11);
			writer.hasten(origin, 3, null, Shield.NONE, List.of());
			Doom doom = writer.present().doom();
			assertNotNull(doom, "There is no " + origin);
			assertEquals(origin, doom.origin());
			assertEquals(3, doom.stage());
			assertEquals(-1, writer.present().homeOf(doom.figure()), "It can still be met at home");
			writer.hasten(null, 3, writer.present().scale().tileAt(doom.seat().x(), doom.seat().z()), Shield.NONE, List.of());
			int hold = writer.present().doom().standing().getFirst().id();
			assertTrue(writer.present().doom().exposed() < doom.exposed());
			defy(writer, Defiance.Kind.RAZE, hold);
			assertTrue(writer.present().doom().standing().isEmpty());
			int town = writer.realms().values().iterator().next().getFirst().id();
			defy(writer, Defiance.Kind.READY, town);
			assertTrue(writer.present().doom().ready().contains(town));
			defy(writer, Defiance.Kind.MARCH, -1);
			assertEquals(-1, writer.present().doom().march(), "Nobody has sworn to march");
			writer.realms().keySet().forEach(civ -> defy(writer, Defiance.Kind.PACT, civ));
			assertTrue(writer.present().wars().isEmpty(), "Allies fight each other");
			defy(writer, Defiance.Kind.MARCH, -1);
			assertTrue(writer.present().doom().march() >= 0);
			Defiance.Kind way = origin.ordinal() % 2 == 0 ? Defiance.Kind.SLAY : Defiance.Kind.APPEASE;
			defy(writer, way, -1);
			assertTrue(writer.present().doom().isOver());
			if (origin.isMortal()) assertEquals(way == Defiance.Kind.APPEASE, writer.present().figure(doom.figure()).isAlive());
			live(writer, 8);
			assertTrue(writer.present().blightOf(doom.figure()).isEmpty(), "The land did not heal");
			assertTrue(writer.present().doom().isOver(), "The next one came too soon");
			assertEquals("the Doombreaker", Legend.of(writer.history(), writer.present().told(), "Tosid").byname());
		}
	}

	@Test
	void alliesCanWinWithoutAPlayerAtTheirSide() {
		int won = 0, lost = 0;
		for (long seed = 1; seed <= 12; seed++) {
			Chronicler writer = writer(made, seed);
			writer.hasten(null, 3, null, Shield.NONE, List.of());
			writer.realms().keySet().forEach(civ -> defy(writer, Defiance.Kind.PACT, civ));
			defy(writer, Defiance.Kind.MARCH, -1);
			live(writer, 2);
			if (writer.present().doom().fate() == Doom.Fate.BROKEN) won++;
			else lost++;
		}
		assertTrue(won > 0 && lost > 0, won + " won, " + lost + " lost");
	}
}
