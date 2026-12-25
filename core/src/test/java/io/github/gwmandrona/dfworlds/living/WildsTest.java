package io.github.gwmandrona.dfworlds.living;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.*;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Beasts, evil and elves change the wilds of the built-in sample world. */
class WildsTest {
	private static final List<String> KINDS = List.of(Events.LAND_CLAIMED, Events.LAND_BLIGHTED, Events.LAND_HEALED);
	private static DfWorld sample;

	@BeforeAll
	static void load(@TempDir Path empty) { sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE); }

	private static boolean isEvil(Chronicler chronicler, Coord tile) { return chronicler.history().world().tile(tile.x(), tile.y()).isEvil(); }

	private static HistoricalFigure necromancer(Chronicler chronicler) {
		return chronicler.present().sites().stream().filter(s -> s.type().equals("tower")).flatMap(s -> chronicler.present().livingAt(s.id()).stream())
			.map(chronicler.present()::figure).filter(f -> !f.fields().all("interaction_knowledge").isEmpty()).findFirst().orElseThrow();
	}

	@Test
	void theWildsChangeButNotTooMuch() {
		Map<String, Integer> all = new TreeMap<>();
		for (long seed = 1; seed <= 6; seed++) {
			Chronicler chronicler = new Chronicler(sample, List.of(), seed);
			for (int season = 0; season < 200; season++) {
				for (HistoricalEvent e : chronicler.pass(Shield.NONE, List.of())) {
					if (!KINDS.contains(e.type())) continue;
					if (season < 20) all.merge(e.type(), 1, Integer::sum);
					String told = new Teller(chronicler.history()).tell(e).orElseThrow();
					assertFalse(told.contains("unknown") || told.contains("  ") || told.contains("null"), told);
					if (seed == 1 && season < 60) System.out.println(told);
				}
				Wilderness wilds = chronicler.present().wilderness();
				Set<Coord> homes = chronicler.present().sites().stream().filter(s -> chronicler.present().people(s.id()) > 0).map(Site::coord).collect(Collectors.toSet());
				wilds.claims().forEach((tile, claim) -> {
					HistoricalFigure beast = chronicler.present().figure(claim.beast());
					assertTrue(beast.isAlive() && Beasts.isBeast(beast), "The dead hold no land");
					assertTrue(Wilds.distance(chronicler.present().site(claim.lair()).coord(), tile) <= 2);
					assertFalse(sample.tile(tile.x(), tile.y()).biome().isOcean());
				});
				wilds.evil().forEach((tile, evil) -> {
					assertEquals(evil, isEvil(chronicler, tile));
					assertNotEquals(evil, sample.tile(tile.x(), tile.y()).isEvil(), "It is as exported");
					assertFalse(evil && homes.contains(tile) && sample.tile(tile.x(), tile.y()).isEvil());
				});
			}
			assertTrue(chronicler.present().wilderness().claims().size() < sample.tiles().size() / 8);
		}
		System.out.println("In 6 times 5 years: " + all);
		for (String kind : List.of(Events.LAND_CLAIMED, Events.LAND_BLIGHTED)) assertTrue(all.getOrDefault(kind, 0) >= 3, "Hardly any " + kind + ": " + all);
	}

	@Test
	void theLandIsFreeOnceItsBeastIsDead() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 3);
		List<HistoricalEvent> log = new ArrayList<>();
		while (chronicler.present().wilderness().claims().isEmpty()) log.addAll(chronicler.pass(Shield.NONE, List.of()));
		Wilderness before = chronicler.present().wilderness();
		int beast = before.claims().values().iterator().next().beast();
		assertEquals(before, new Chronicler(sample, log, 3).present().wilderness(), "A saved game remembers it");
		assertTrue(before.without(Set.of(beast)).claims().values().stream().noneMatch(c -> c.beast() == beast));
		chronicler.pass(Shield.NONE, List.of(new Deed(Deed.Kind.SLEW, beast, -1, sample.currentYear(), "Steve")));
		assertTrue(chronicler.present().wilderness().claims().values().stream().noneMatch(c -> c.beast() == beast));
	}

	@Test
	void evilDiesAwayOnceNobodyFeedsIt() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 5);
		HistoricalFigure necromancer = necromancer(chronicler);
		Shield shield = new Shield(Set.of(), Set.of(necromancer.id()), Set.of());
		for (int season = 0; season < 40; season++) chronicler.pass(shield, List.of());
		Set<Coord> blight = Set.copyOf(chronicler.present().blightOf(necromancer.id()));
		assertTrue(blight.size() >= 4, blight.size() + " tiles in ten years");
		blight.forEach(tile -> assertTrue(isEvil(chronicler, tile)));
		chronicler.pass(shield, List.of(new Deed(Deed.Kind.SLEW, necromancer.id(), -1, sample.currentYear(), "Steve")));
		int left = chronicler.present().blightOf(necromancer.id()).size();
		assertTrue(left < blight.size() && left > 0, "Not all at once: " + left);
		for (int season = 0; season < 20; season++) chronicler.pass(shield, List.of());
		assertTrue(chronicler.present().blightOf(necromancer.id()).isEmpty());
		blight.forEach(tile -> assertFalse(isEvil(chronicler, tile)));
	}

	@Test
	void elvesHealTheLandAroundTheirHomes() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 5);
		Site retreat = chronicler.present().sites().stream().filter(s -> s.type().equals("forest retreat")).findFirst().orElseThrow();
		// Far from any tower, so nobody makes it evil again.
		Coord tile = sample.tiles().stream().map(t -> new Coord(t.x(), t.y())).filter(c -> Wilds.distance(c, retreat.coord()) == 1
			&& !sample.tile(c.x(), c.y()).biome().isOcean() && !sample.tile(c.x(), c.y()).isEvil()).findFirst().orElseThrow();
		assertEquals(1, chronicler.shift(tile, true, Shield.NONE, List.of()).size());
		assertTrue(isEvil(chronicler, tile));
		List<String> told = new ArrayList<>();
		for (int season = 0; season < 100 && isEvil(chronicler, tile); season++) {
			chronicler.pass(Shield.NONE, List.of()).stream().filter(e -> e.isType(Events.LAND_HEALED)).forEach(e -> told.add(new Teller(chronicler.history()).tell(e).orElseThrow()));
		}
		assertFalse(isEvil(chronicler, tile));
		assertTrue(told.getFirst().contains("the elves of "), told.toString());
	}

	@Test
	void aPlayerCanDriveEvilOut() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 1);
		Coord tile = sample.tiles().stream().filter(t -> t.isEvil() && !t.biome().isOcean()).map(t -> new Coord(t.x(), t.y())).findFirst().orElseThrow();
		List<HistoricalEvent> events = chronicler.cleanse(tile, "Steve", Shield.NONE, List.of());
		assertEquals(1, events.size());
		assertTrue(new Teller(chronicler.history()).tell(events.getFirst()).orElseThrow().contains("Steve drove the evil from the land near "));
		assertEquals("Steve the Cleanser", Legend.of(chronicler.history(), events, "Steve").fullName());
		assertFalse(isEvil(chronicler, tile));
		assertEquals(Map.of(tile, events.getFirst()), Wilderness.causes(events));
		assertTrue(chronicler.cleanse(tile, "Steve", Shield.NONE, List.of()).isEmpty(), "There is none left");
	}

	@Test
	void landCanBeSpared() {
		Chronicler still = new Chronicler(sample, List.of(), 1), home = new Chronicler(sample, List.of(), 1);
		still.spare(Set.of(), true);
		Set<Coord> spared = home.present().sites().stream().map(Site::coord).collect(Collectors.toSet());
		home.spare(spared, false);
		for (int season = 0; season < 100; season++) {
			assertTrue(still.pass(Shield.NONE, List.of()).stream().noneMatch(e -> KINDS.contains(e.type())));
			assertTrue(home.pass(Shield.NONE, List.of()).stream().filter(e -> KINDS.contains(e.type())).flatMap(e -> Wilderness.tilesOf(e).stream()).noneMatch(spared::contains));
		}
	}
}
