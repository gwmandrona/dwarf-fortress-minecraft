package io.github.gwmandrona.dfworlds.society;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.living.Chronicler;
import io.github.gwmandrona.dfworlds.living.Shield;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Residents;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SocietyTest {
	@Test
	void tiesGoBothWays(@TempDir Path empty) {
		History history = new History(new ExportLibrary(empty).load(ExportLibrary.SAMPLE));
		Residents residents = new Residents(history);
		Set<Tie.Kind> kinds = EnumSet.noneOf(Tie.Kind.class);
		int people = 0, alone = 0;
		for (Site town : history.world().sites()) {
			List<HistoricalFigure> here = residents.of(town.id());
			for (HistoricalFigure person : here) {
				List<Tie> ties = Ties.of(history, person, here);
				people++;
				if (ties.isEmpty()) alone++;
				assertEquals(ties.size(), ties.stream().map(Tie::other).distinct().count(), "Someone counts twice");
				for (Tie tie : ties) {
					kinds.add(tie.kind());
					assertNotEquals(person.id(), tie.other());
					HistoricalFigure other = history.world().figure(tie.other());
					if (!here.contains(other)) continue;
					Tie back = Ties.of(history, other, here).stream().filter(t -> t.other() == person.id()).findFirst().orElseThrow();
					Tie.Kind expected = switch (tie.kind()) { case PARENT -> Tie.Kind.CHILD; case CHILD -> Tie.Kind.PARENT; default -> tie.kind(); };
					assertEquals(expected, back.kind(), person.name() + " and " + other.name());
				}
				for (String line : Ties.describe(history, ties)) assertFalse(line.contains("forgotten"), line);
			}
		}
		assertTrue(kinds.containsAll(EnumSet.of(Tie.Kind.SPOUSE, Tie.Kind.FRIEND, Tie.Kind.GRUDGE)), "Only " + kinds);
		assertTrue(alone * 2 < people, alone + " of " + people + " have nobody");
	}

	@Test
	void theExportComesBeforeInvention(@TempDir Path empty) {
		History history = new History(new ExportLibrary(empty).load(ExportLibrary.SAMPLE));
		int found = 0;
		for (HistoricalFigure person : history.world().figures()) {
			for (HistoricalFigure.Relationship grudge : person.relationships()) {
				if (!grudge.type().contains("grudge")) continue;
				Tie tie = Ties.of(history, person, List.of()).stream().filter(t -> t.other() == grudge.figureId()).findFirst().orElse(null);
				if (tie == null) continue;
				assertTrue(tie.recorded());
				found++;
			}
		}
		assertTrue(found > 0);
	}

	@Test
	void recentHistoryIsFelt(@TempDir Path empty) {
		// The sample ends in quiet years.
		Chronicler chronicler = new Chronicler(new ExportLibrary(empty).load(ExportLibrary.SAMPLE), List.of(), 5);
		for (int season = 0; season < 60; season++) chronicler.pass(Shield.NONE, List.of());
		History history = chronicler.history();
		Residents residents = new Residents(history);
		Fortunes fortunes = new Fortunes(history);
		List<Thought> all = new ArrayList<>();
		for (Site town : history.world().sites()) {
			for (HistoricalFigure person : residents.of(town.id())) all.addAll(fortunes.of(person, Ties.of(history, person, residents.of(town.id())), town.id()));
		}
		all.stream().map(Thought::words).distinct().limit(30).forEach(System.out::println);
		assertTrue(all.size() >= 5, "Only " + all.size() + " thoughts");
		for (Thought thought : all) {
			assertTrue(Character.isUpperCase(thought.words().codePointAt(0)) && thought.words().endsWith("."), thought.words());
		}
	}

	@Test
	void moodsFollowThoughtsAndNeeds() {
		assertEquals(Mood.CONTENT, Mood.of(List.of(), 1));
		assertEquals(Mood.UNHAPPY, Mood.of(List.of(), 3));
		assertEquals(Mood.MISERABLE, Mood.of(List.of(new Thought("death:1", "She is dead.", -40, 0)), 0));
		assertEquals(Mood.HAPPY, Mood.of(List.of(new Thought("a", "A.", 30, 0), new Thought("b", "B.", -5, 0)), 0));
	}

	@Test
	void friendshipHasRanksAndMemories() {
		Regard regard = Regard.NEW;
		assertEquals(Regard.Rank.ACQUAINTANCE, regard.rank());
		regard = regard.change(30, "You kept your promise to me.").change(4, "You gave me a gift.").change(4, "You gave me a gift.").change(2, "");
		assertEquals(Regard.Rank.FRIEND, regard.rank());
		assertEquals(List.of("You gave me a gift.", "You kept your promise to me."), regard.memories());
		assertEquals(Regard.Rank.HATED, regard.change(-500, "You killed my wife.").rank());
		assertEquals(-Regard.LIMIT, regard.change(-500, "").score());
	}

	@Test
	void everyNeedTakesItsTime() {
		for (Need need : Need.values()) {
			assertEquals(0, need.after(0));
			assertEquals(Need.UNMET, need.after(1_000_000));
			assertTrue(Math.abs(need.after(need.ticksTo(Need.PRESSING)) - Need.PRESSING) <= 1);
		}
	}
}
