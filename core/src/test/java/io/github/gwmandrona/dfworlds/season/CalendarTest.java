package io.github.gwmandrona.dfworlds.season;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.Biome;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CalendarTest {
	@Test
	void everyTownCelebratesOnceASeason(@TempDir Path empty) {
		Calendar calendar = new Calendar(new ExportLibrary(empty).load(ExportLibrary.SAMPLE));
		Set<String> names = new HashSet<>();
		for (String race : List.of("DWARF", "HUMAN", "ELF")) {
			for (Season season : Season.values()) {
				Festival festival = calendar.festival(7, 1, race, 200, season);
				names.add(festival.name());
				assertTrue(festival.has(Act.DANCE) && (festival.has(Act.RACE) || festival.has(Act.THROWING)));
				assertTrue(festival.within().startsWith("the "));
			}
		}
		assertEquals(12, names.size());
	}

	@Test
	void festivalsFitIntoTheirSeasonAndAreSpreadOut() {
		for (int minutes : new int[] {1, 5, 15, 60, 240}) {
			int season = minutes * 1200, length = Calendar.length(season);
			Set<Integer> starts = new HashSet<>();
			for (int site = 0; site < 200; site++) {
				int start = Calendar.start(site, 200, Season.AUTUMN, season);
				starts.add(start);
				assertTrue(start >= 0 && start + length <= season);
				assertTrue(Calendar.isOn(site, 200, Season.AUTUMN, start, season) && Calendar.isOn(site, 200, Season.AUTUMN, start + length - 1, season));
				assertFalse(Calendar.isOn(site, 200, Season.AUTUMN, start - 1, season) || Calendar.isOn(site, 200, Season.AUTUMN, start + length, season));
			}
			assertTrue(minutes < 15 || starts.size() > 100);
		}
		assertEquals(24_000, Calendar.length(72_000), "A whole day, so that there is an evening");
		assertFalse(Calendar.isOn(1, 200, Season.SPRING, 0, 0), "Time stands still");
	}

	@Test
	void aboutOneWinterInFourIsHardAndNeighborsShareIt() {
		int hard = 0;
		for (int year = 0; year < 4000; year++) {
			boolean here = Climate.isHard(5, year, 21, 34);
			assertEquals(here, Climate.isHard(5, year, 29, 30));
			if (here) hard++;
		}
		assertTrue(hard > 800 && hard < 1200, hard + " of 4000");
		assertTrue(Climate.isWarm(Biome.DESERT_SAND) && Climate.isWarm(Biome.SWAMP_MANGROVE) && !Climate.isWarm(Biome.TUNDRA));
	}

	@Test
	void occasionsSurviveBeingWrittenDown() {
		Occasion tin = Occasion.of(3, "The Tin|Festival", List.of("foot_race", "dance_competition", "dance_performance", "nonsense"));
		assertEquals(List.of(Act.RACE, Act.DANCE), tin.acts());
		assertEquals(tin, Occasion.parse(tin.toString()).orElseThrow());
		assertTrue(Occasion.parse("").isEmpty());
	}
}
