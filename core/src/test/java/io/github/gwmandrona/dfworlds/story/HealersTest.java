package io.github.gwmandrona.dfworlds.story;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HealersTest {
	private static HistoricalFigure person(int id, int born, String skill, int xp) {
		return new HistoricalFigure(id, "urist", "DWARF", "MALE", HistoricalFigure.MALE, born, -1, "", false, false, List.of(), List.of(),
			List.of(), List.of(), List.of(new HistoricalFigure.Skill(skill, xp)), List.of(), List.of(), Fields.EMPTY);
	}

	@Test
	void thePersonWhoKnowsMostHeals(@TempDir Path empty) {
		History history = new History(new ExportLibrary(empty).load(ExportLibrary.SAMPLE));
		Residents residents = new Residents(history);
		List<HistoricalFigure> people = List.of(person(9001, 60, "SWORD", 9000), person(9002, 60, "SUTURE", 500),
			person(9003, 60, "SURGERY", 700), person(9004, 120, "SURGERY", 5000));
		assertEquals(9003, Healers.among(people, residents, 125).orElseThrow().id(), "a child or a swordsman was chosen");
		assertEquals(9001, Healers.among(people.subList(0, 1), residents, 125).orElseThrow().id(), "nobody helps");
		for (Site site : history.world().sites()) {
			List<HistoricalFigure> here = residents.of(site.id());
			boolean adults = here.stream().anyMatch(f -> 125 - f.birthYear() >= 18);
			assertTrue(Healers.among(here, residents, 125).isPresent() == adults, "No healer in " + site.name());
		}
	}
}
