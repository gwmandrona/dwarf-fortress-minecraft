package io.github.gwmandrona.dfworlds.living;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Deed;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StrangeMoodTest {
	private static DfWorld sample;

	@BeforeAll
	static void load(@TempDir Path empty) {
		sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
	}

	private static StrangeMood anyMood(Chronicler chronicler, long seed) {
		Random random = new Random(seed);
		List<HistoricalFigure> people = chronicler.present().sites().stream().filter(s -> chronicler.present().holderOf(s) >= 0)
			.flatMap(s -> chronicler.present().residents(s.id()).stream()).toList();
		return chronicler.inspire(people.get(random.nextInt(people.size())).id(), random).orElseThrow();
	}

	private static List<String> firstItems(StrangeMood mood) {
		return mood.wants().stream().map(w -> w.what().items().getFirst()).toList();
	}

	@Test
	void moodsComeAndGoWithoutAPlayer() {
		Set<String> kinds = new TreeSet<>(), madness = new TreeSet<>();
		for (long seed = 1; seed <= 5; seed++) {
			Chronicler chronicler = new Chronicler(sample, List.of(), seed);
			Set<Integer> mad = Set.of();
			for (int season = 0; season < 800; season++) {
				List<HistoricalEvent> events = chronicler.pass(Shield.NONE, List.of());
				for (int id : mad) assertFalse(chronicler.present().figure(id).isAlive(), "Someone who lost their mind lives on");
				mad = Set.copyOf(chronicler.present().mad().keySet());
				Teller teller = new Teller(chronicler.history());
				for (HistoricalEvent event : events) {
					if (event.type().equals(Events.CREATED)) {
						kinds.add(event.fields().get(Events.MOOD));
						Artifact made = chronicler.history().artifact(event.fields().getInt("artifact_id")).orElseThrow();
						assertTrue(made.description().startsWith("This is a"), made.description());
						Form.valueOf(made.fields().get("form"));
						assertTrue(teller.tell(event).orElseThrow().contains("mood") || teller.tell(event).orElseThrow().contains("possessed"));
					}
					if (event.type().equals(Events.WENT_MAD)) {
						madness.add(event.fields().get("madness"));
						assertTrue(teller.tell(event).isPresent());
					}
				}
			}
		}
		assertEquals(5, kinds.size(), "Only " + kinds);
		assertEquals(3, madness.size(), "Only " + madness);
	}

	@Test
	void everyMoodCanBeSatisfied() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 3);
		for (int seed = 0; seed < 500; seed++) {
			StrangeMood mood = anyMood(chronicler, seed);
			assertNotEquals(StrangeMood.Kind.FELL, mood.kind(), "A player cannot help with that");
			assertTrue(mood.wants().size() >= 2 && mood.wants().stream().allMatch(w -> w.count() > 0 && w.count() <= 64));
			assertEquals(mood.wants().size(), mood.wants().stream().map(StrangeMood.Want::what).distinct().count(), "Asks twice for the same");
			assertFalse(mood.name().isBlank());
			assertFalse(mood.plea(mood.wants().stream().map(StrangeMood.Want::what).toList()).isBlank());
			assertTrue(mood.form().isCharm() || !mood.form().itemOf("gold").contains("%"));
		}
	}

	@Test
	void whatAPlayerBroughtIsRememberedAndGivenAway() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 5);
		StrangeMood mood = anyMood(chronicler, 1);
		int year = chronicler.present().year();
		List<HistoricalEvent> log = new ArrayList<>(chronicler.conclude(mood, firstItems(mood), "gurt", null, Shield.NONE, List.of()));
		assertEquals(year, chronicler.present().year(), "Time passed");
		HistoricalEvent made = log.getLast();
		assertTrue(new Teller(chronicler.history()).tell(made).orElseThrow().endsWith(" with what gurt had brought."));
		int id = made.fields().getInt("artifact_id");
		Artifact artifact = chronicler.history().artifact(id).orElseThrow();
		assertEquals(mood.siteId(), artifact.siteId());
		assertEquals(mood.wants().getFirst().what().materialOf(firstItems(mood).getFirst()).orElseThrow(), artifact.material());

		log.addAll(chronicler.pass(new Shield(Set.of(), Set.of(), Set.of(id)), List.of(new Deed(Deed.Kind.GIFTED, id, mood.siteId(), year, "gurt"))));
		artifact = chronicler.history().artifact(id).orElseThrow();
		assertEquals(-1, artifact.siteId(), "The town still has it");
		assertEquals(-1, artifact.holderId());
		Chronicler again = new Chronicler(sample, log, 5);
		assertEquals(chronicler.history().world().artifacts().toString(), again.history().world().artifacts().toString());
	}

	@Test
	void theMadDieEvenIfAPlayerIsNear() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 6);
		StrangeMood mood = anyMood(chronicler, 2);
		chronicler.conclude(mood, List.of(), "", Madness.RAVING, Shield.NONE, List.of());
		assertEquals(Madness.RAVING, chronicler.present().mad().get(mood.figureId()));
		assertTrue(chronicler.history().world().figure(mood.figureId()).isAlive());
		chronicler.pass(new Shield(Set.of(mood.siteId()), Set.of(mood.figureId()), Set.of()), List.of());
		HistoricalFigure maker = chronicler.history().world().figure(mood.figureId());
		assertFalse(maker.isAlive());
		assertTrue(chronicler.present().mad().isEmpty());
	}
}
