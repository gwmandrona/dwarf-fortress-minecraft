package io.github.gwmandrona.dfworlds.underworld;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.living.*;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.*;
import io.github.gwmandrona.dfworlds.terrain.Spire;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UnderworldTest {
	private static DfWorld sample;

	@BeforeAll
	static void load(@TempDir Path empty) {
		sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
	}

	private static HistoricalEvent opened(List<HistoricalEvent> events) {
		return events.stream().filter(e -> e.isType(Events.OPENED)).findFirst().orElseThrow();
	}

	@Test
	void everyWarningComesBeforeTheWayOpens() {
		assertEquals(Omen.FIRST, Omen.at(Spire.TOP));
		int seen = 0;
		for (int y = Spire.TOP; !Omen.opens(y); y--) {
			assertTrue(Omen.at(y).ordinal() >= seen);
			seen = Omen.at(y).ordinal();
		}
		assertEquals(Omen.LAST.ordinal(), seen);
	}

	@Test
	void aRulingDemonIsNotFoundBelow() {
		History history = new History(sample);
		HistoricalFigure ruler = Demons.escaped(history).orElseThrow();
		assertTrue(Demons.tale(history).contains(history.figureName(ruler.id())), Demons.tale(history));
		Chronicler chronicler = new Chronicler(sample, List.of(), 3);
		HistoricalEvent event = opened(chronicler.breach(10, 10, "Urist", Shield.NONE, List.of()));
		int lord = History.id(event, "hfid");
		assertNotEquals(ruler.id(), lord);
		HistoricalFigure figure = chronicler.history().figure(lord).orElseThrow();
		assertTrue(Demons.isDemon(figure.race()) && figure.isAlive() && !figure.name().isBlank());
		assertTrue(chronicler.history().homeOf(figure).isEmpty());
		String told = new Teller(chronicler.history()).tell(event).orElseThrow();
		assertTrue(told.contains("Urist dug too deep near "), told);
	}

	@Test
	void aDemonThatHistoryKnowsWaitsBelow() {
		List<HistoricalFigure> figures = new ArrayList<>(sample.figures());
		int id = figures.stream().mapToInt(HistoricalFigure::id).max().orElseThrow() + 5;
		figures.add(new HistoricalFigure(id, "ngoso the last night", "DEMON_1", "DEFAULT", -1, -1, -1, "", false, false, List.of(), List.of(),
			List.of(), List.of(), List.of(), List.of(), List.of(), Fields.EMPTY));
		DfWorld.Builder world = new DfWorld.Builder();
		world.name = sample.name();
		world.englishName = sample.englishName();
		world.width = sample.width();
		world.height = sample.height();
		world.currentYear = sample.currentYear();
		world.tiles = sample.tiles();
		world.sites = List.copyOf(sample.sites());
		world.entities = List.copyOf(sample.entities());
		world.creatures = List.copyOf(sample.creatures());
		world.events = List.copyOf(sample.events());
		world.figures = figures;
		Chronicler chronicler = new Chronicler(world.build(), List.of(), 3);
		assertEquals(id, History.id(opened(chronicler.breach(10, 10, "Urist", Shield.NONE, List.of())), "hfid"));
		assertNotEquals(id, History.id(opened(chronicler.breach(900, 10, "Urist", Shield.NONE, List.of())), "hfid"));
	}

	@Test
	void demonsTroubleTheLandUntilTheWayIsSealed() {
		for (long seed = 1; seed <= 4; seed++) {
			Chronicler chronicler = new Chronicler(sample, List.of(), seed);
			Site town = sample.sites().stream().filter(s -> s.type().equals("hamlet") && s.ownerId() >= 0).findFirst().orElseThrow();
			List<HistoricalEvent> log = new ArrayList<>(chronicler.breach(256 * (town.coord().x() - sample.width() / 2), 256 * (town.coord().y() - sample.height() / 2),
				"Urist", Shield.NONE, List.of()));
			int lord = History.id(opened(log), "hfid");
			for (int season = 0; season < 40; season++) log.addAll(chronicler.pass(Shield.NONE, List.of()));
			long attacks = log.stream().filter(e -> e.isType(Events.BEAST_ATTACKED) && History.id(e, "attacker_hfid") == lord).count();
			assertTrue(attacks >= 3, "Only " + attacks + " attacks in ten years");
			assertTrue(chronicler.present().figure(lord).isAlive(), "The demon died where nobody could follow");
			// It goes on the same way after the game was closed.
			Chronicler loaded = new Chronicler(sample, log, seed);
			assertEquals(chronicler.present().breaches().stream().toList(), loaded.present().breaches().stream().toList());

			List<HistoricalEvent> sealed = new ArrayList<>(chronicler.pass(Shield.NONE, List.of(new Deed(Deed.Kind.SEALED, lord, town.id(), 130, "Urist"))));
			assertTrue(chronicler.present().breaches().isEmpty());
			sealed.clear();
			for (int season = 0; season < 40; season++) sealed.addAll(chronicler.pass(Shield.NONE, List.of()));
			assertTrue(sealed.stream().noneMatch(e -> History.id(e, "attacker_hfid") == lord), "The seal does not hold");
			chronicler.pass(Shield.NONE, List.of(new Deed(Deed.Kind.UNSEALED, lord, town.id(), 140, "Urist"), new Deed(Deed.Kind.SLEW, lord, -1, 140, "Urist")));
			assertFalse(chronicler.present().figure(lord).isAlive());
			assertEquals(1, chronicler.present().breaches().size());
			assertTrue(chronicler.pass(Shield.NONE, List.of()).stream().noneMatch(e -> History.id(e, "attacker_hfid") == lord));
		}
	}

	@Test
	void fiendsHaveTheNamesOfTheWorld() {
		Set<String> names = Set.of(Fiend.BRUTE.nameIn(sample), Fiend.REAVER.nameIn(sample), Fiend.SLAG.nameIn(sample), Fiend.FLAME.nameIn(sample));
		assertEquals(4, names.size());
		assertEquals("horned fiend", Fiend.BRUTE.nameIn(sample));
		assertFalse(Fiend.FLAME.climbsOut());
	}
}
