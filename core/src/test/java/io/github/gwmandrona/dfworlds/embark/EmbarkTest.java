package io.github.gwmandrona.dfworlds.embark;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Residents;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EmbarkTest {
	private static final int DWARVES = 0, HUMANS = 1, ELVES = 2, GOBLINS = 3;

	@TempDir
	Path empty;

	private DfWorld sample() {
		return new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
	}

	private static Peoples peoples(DfWorld world) {
		History history = new History(world);
		return new Peoples(history, new Residents(history));
	}

	@Test
	void everyPeopleWithATownCanBeChosen() {
		List<People> living = peoples(sample()).living();
		assertEquals(List.of("DWARF", "ELF", "GOBLIN", "HUMAN"), living.stream().map(People::race).sorted().toList());
		assertTrue(living.stream().allMatch(p -> !p.homes().isEmpty()));
		// Ruins, camps, lairs, a necromancer's tower and the kobolds' cave.
		assertTrue(living.stream().flatMap(p -> p.homes().stream()).allMatch(h -> h.siteId() <= 15), living.toString());
		living.forEach(p -> System.out.println("Embark " + p));
	}

	@Test
	void aWorldWithoutTownsLeavesNobodyToComeFrom() {
		DfWorld.Builder nothing = new DfWorld.Builder();
		assertEquals(List.of(), peoples(nothing.build()).living());
	}

	@Test
	void originsDecideWhoIsAnEnemy() {
		DfWorld world = sample();
		Peoples peoples = peoples(world);
		for (People people : peoples.living()) {
			Map<Integer, Integer> scores = peoples.firstImpressions(world.entity(people.civId()));
			Reputation reputation = new Reputation(scores);
			assertEquals(Reputation.Rank.RESPECTED, reputation.rank(people.civId()));
			assertEquals(people.enemies().size(), scores.keySet().stream().filter(c -> reputation.rank(c) == Reputation.Rank.ENEMY).count());
		}
		assertTrue(peoples.firstImpressions(world.entity(GOBLINS)).get(DWARVES) < 0);
		assertEquals(Map.of(ELVES, Peoples.AT_HOME, GOBLINS, Peoples.UNEASY), peoples.firstImpressions(world.entity(ELVES)));
		// Their war is over.
		assertFalse(peoples.firstImpressions(world.entity(HUMANS)).containsKey(GOBLINS));
	}

	@Test
	void usualLoadoutsSpendNearlyEverything() {
		for (String race : List.of("DWARF", "HUMAN", "ELF", "GOBLIN", "")) {
			Loadout usual = Loadout.usual(race);
			assertTrue(usual.isAllowed(race), race + " costs " + usual.cost());
			assertTrue(usual.pointsLeft() <= 2, race + " leaves " + usual.pointsLeft());
		}
	}

	@Test
	void theRulesHold() {
		assertEquals(15, Loadout.skillCost(5));
		assertTrue(Loadout.EMPTY.isAllowed(""));
		assertFalse(Loadout.EMPTY.with(Skill.ARCHER, 6).isAllowed(""));
		assertFalse(Loadout.EMPTY.with(Skill.ARCHER, -1).isAllowed(""));
		assertFalse(Loadout.EMPTY.with(Good.BOW, 2).isAllowed(""));
		assertFalse(Loadout.EMPTY.with(Good.BOW, -1).with(Good.DOG, 1).isAllowed(""));
		assertFalse(Loadout.EMPTY.with(Good.EMERALD, Integer.MAX_VALUE).isAllowed(""));
		assertFalse(Loadout.EMPTY.with(Good.DWARVEN_ALE, 1).isAllowed("ELF"));
		assertTrue(Loadout.EMPTY.with(Good.DWARVEN_ALE, 1).soldTo("ELF").isAllowed("ELF"));
		assertFalse(Loadout.EMPTY.with(Skill.ARCHER, 5).with(Skill.FIGHTER, 5).with(Skill.AXEMAN, 5).with(Good.CAT, 1).isAllowed(""));
	}
}
