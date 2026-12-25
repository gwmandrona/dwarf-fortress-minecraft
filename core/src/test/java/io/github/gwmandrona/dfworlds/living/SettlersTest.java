package io.github.gwmandrona.dfworlds.living;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Towns of the built-in sample world grow, shrink and found villages. */
class SettlersTest {
	private static DfWorld sample;

	@BeforeAll
	static void load(@TempDir Path empty) { sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE); }

	@Test
	void townsGrowEmptyOutAndFoundVillages() {
		Map<String, Integer> early = new TreeMap<>(), all = new TreeMap<>();
		for (long seed = 1; seed <= 6; seed++) {
			Chronicler chronicler = new Chronicler(sample, List.of(), seed);
			long settlements = sample.sites().stream().filter(s -> Present.capacity(s) > 40).count();
			for (int season = 0; season < 400; season++) {
				for (HistoricalEvent e : chronicler.pass(Shield.NONE, List.of())) {
					if (!List.of(Events.GREW, Events.SHRANK, Events.WALLED, Events.FOUNDED).contains(e.type())) continue;
					all.merge(e.type(), 1, Integer::sum);
					if (season < 40) early.merge(e.type(), 1, Integer::sum);
					String told = new Teller(chronicler.history()).tell(e).orElseThrow();
					assertFalse(told.contains("unknown") || told.contains("  ") || told.contains("null"), told);
					if (all.get(e.type()) <= 2) System.out.println(told);
					if (e.isType(Events.SHRANK)) assertTrue(told.contains(" for fear of ") || told.contains(" plundered it") || told.contains(" live under ") || told.contains(" enough to eat"), told);
				}
			}
			Present present = chronicler.present();
			assertTrue(present.villages().size() <= Math.max(3, settlements / 4), present.villages().size() + " villages");
			List<WorldScale.Area> areas = present.sites().stream().map(present.scale()::areaOf).toList();
			for (int id : present.villages().keySet()) {
				WorldScale.Area area = present.scale().areaOf(present.site(id));
				assertEquals(1, areas.stream().filter(a -> a.maxX() >= area.minX() && a.minX() <= area.maxX() && a.maxZ() >= area.minZ() && a.minZ() <= area.maxZ()).count(), "On top of another place");
			}
			present.population().forEach((id, people) -> assertTrue(people <= present.roomIn(id) * 5 / 4 + 1, people + " in " + present.site(id)));
		}
		System.out.println("In 6 times 10 years: " + early + ", in 6 times 100 years: " + all);
		for (String type : List.of(Events.GREW, Events.SHRANK, Events.WALLED, Events.FOUNDED)) {
			assertTrue(early.getOrDefault(type, 0) >= 3, "Hardly any " + type + ": " + early);
		}
		assertTrue(all.values().stream().mapToInt(i -> i).sum() < 6 * 300, "Too much happens: " + all);
	}

	@Test
	void villagesFillUpAndNobodyFoundsThemWhereTheyMayNot() {
		Chronicler still = new Chronicler(sample, List.of(), 2);
		still.settleOn(Land.NONE);
		for (int season = 0; season < 200; season++) assertTrue(still.pass(Shield.NONE, List.of()).stream().noneMatch(e -> e.isType(Events.FOUNDED)));
		Chronicler chronicler = new Chronicler(sample, List.of(), 2);
		int village = -1;
		for (int season = 0; season < 400 && village < 0; season++) {
			village = chronicler.pass(Shield.NONE, List.of()).stream().filter(e -> e.isType(Events.FOUNDED)).mapToInt(e -> e.fields().getInt("site_id")).findFirst().orElse(-1);
		}
		assertTrue(village >= 0, "No village");
		assertTrue(chronicler.present().people(village) >= 25);
		assertFalse(new Residents(chronicler.history()).of(village).isEmpty(), "Nobody with a name went along");
		for (int season = 0; season < 40; season++) chronicler.pass(new Shield(Set.of(village), Set.of(), Set.of()), List.of());
		assertTrue(chronicler.present().people(village) > 60, chronicler.present().people(village) + " people after ten years");
	}

	@Test
	void whoeverIsAtHomeStaysWhileAPlayerIsThere() {
		for (long seed = 1; seed <= 3; seed++) {
			Chronicler chronicler = new Chronicler(sample, List.of(), seed);
			Set<Integer> towns = new HashSet<>();
			sample.sites().forEach(s -> towns.add(s.id()));
			for (int season = 0; season < 200; season++) {
				assertTrue(chronicler.pass(new Shield(towns, Set.of(), Set.of()), List.of()).stream()
					.noneMatch(e -> e.isType(Events.SHRANK) && towns.contains(e.fields().getInt("site_id"))));
			}
		}
	}
}
