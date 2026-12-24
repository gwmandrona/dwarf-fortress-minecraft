package io.github.gwmandrona.dfworlds.smithing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Residents;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SmithingTest {
	private static int[] roll(int level) {
		int[] counts = new int[Quality.values().length];
		Random random = new Random(5);
		for (int i = 0; i < 20_000; i++) counts[Quality.roll(level, random).ordinal()]++;
		return counts;
	}

	@Test
	void practiceMakesBetterThings() {
		int[] novice = roll(0), legend = roll(SkillLevels.LEGENDARY);
		assertTrue(novice[0] > 16_000 && novice[5] < 20, "Too good for a beginner");
		assertEquals(0.27, legend[5] / 20_000.0, 0.02);
		assertEquals(legend[5], roll(SkillLevels.MAX)[5], "Better than legendary");
	}

	@Test
	void aMasterworkLastsTwiceAsLong() {
		assertEquals(500, Quality.MASTERWORK.durability(250));
		assertEquals(250, Quality.ORDINARY.durability(250));
		assertEquals(0, Quality.ORDINARY.damage());
	}

	@Test
	void workToOrderIsNeverPlain() {
		Random random = new Random(1);
		for (int i = 0; i < 2000; i++) {
			assertTrue(Smith.toOrder(3, random).compareTo(Quality.FINELY_CRAFTED) >= 0);
			assertTrue(Smith.toOrder(9, random).compareTo(Quality.SUPERIOR) >= 0);
			assertFalse(Smith.name(Arms.SWORD, random).isBlank());
		}
	}

	@Test
	void respectHalvesThePrice() {
		int full = Smith.fee(10, Metal.STEEL, Arms.SWORD, false);
		assertEquals(full / 2, Smith.fee(10, Metal.STEEL, Arms.SWORD, true));
		assertTrue(Smith.fee(15, Metal.ADAMANTINE, Arms.BREASTPLATE, false) <= 64, "More than one stack of emeralds");
	}

	@Test
	void onlyDwarvesKnowSteel() {
		assertTrue(Metal.knownTo("DWARF").contains(Metal.STEEL));
		assertFalse(Metal.knownTo("HUMAN").contains(Metal.STEEL));
		assertEquals("dfworlds:steel_pickaxe", Metal.STEEL.itemOf(Arms.PICK));
		assertEquals("iron_helmet", Metal.IRON.itemOf(Arms.HELM));
	}

	@Test
	void everyTownWithPeopleHasASmith() {
		DfWorld world = new ExportLibrary(Path.of("none")).load(ExportLibrary.SAMPLE);
		Residents residents = new Residents(new History(world));
		int year = world.figures().stream().mapToInt(HistoricalFigure::birthYear).max().orElseThrow();
		int towns = 0;
		for (var site : world.sites()) {
			List<HistoricalFigure> people = residents.of(site.id()).stream().filter(f -> year - f.birthYear() >= 18).toList();
			if (people.isEmpty()) continue;
			towns++;
			HistoricalFigure smith = Smith.among(people, residents, year).orElseThrow();
			assertTrue(people.stream().allMatch(f -> Smith.level(f) <= Smith.level(smith)));
		}
		assertTrue(towns > 0);
	}
}
