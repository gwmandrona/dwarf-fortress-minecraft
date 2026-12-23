package io.github.gwmandrona.dfworlds.creature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.creature.Allegiance.Diplomacy;
import io.github.gwmandrona.dfworlds.creature.Allegiance.Member;
import io.github.gwmandrona.dfworlds.creature.Allegiance.Relation;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Goods;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CreatureRulesTest {
	private static final Diplomacy UNKNOWN = (a, b) -> Relation.UNKNOWN;
	private static final Diplomacy WAR = (a, b) -> Relation.WAR;
	private static final Diplomacy PEACE = (a, b) -> Relation.PEACE;

	private static final Member DWARF = new Member(Role.CITIZEN, 1);
	private static final Member HUMAN = new Member(Role.CITIZEN, 2);
	private static final Member GOBLIN = new Member(Role.GOBLIN, 3);
	private static final Member TROLL = new Member(Role.TROLL, 3);
	private static final Member ZOMBIE = new Member(Role.UNDEAD, Allegiance.NO_CIV);
	private static final Member WOLF = new Member(Role.PREDATOR, Allegiance.NO_CIV);

	private static void assertEnemies(boolean expected, Member a, Member b, Diplomacy diplomacy) {
		assertEquals(expected, Allegiance.areEnemies(a, b, diplomacy));
		assertEquals(expected, Allegiance.areEnemies(b, a, diplomacy));
	}

	@Test
	void undeadFightAllTheLivingButNotEachOther() {
		assertEnemies(true, ZOMBIE, DWARF, PEACE);
		assertEnemies(true, ZOMBIE, GOBLIN, PEACE);
		assertEnemies(true, ZOMBIE, WOLF, PEACE);
		assertEnemies(false, ZOMBIE, ZOMBIE, WAR);
	}

	@Test
	void beastsFightEveryPeopleButNotWildlife() {
		Member beast = new Member(Role.BEAST, Allegiance.NO_CIV);
		assertEnemies(true, beast, DWARF, PEACE);
		assertEnemies(true, beast, GOBLIN, PEACE);
		assertEnemies(true, beast, ZOMBIE, PEACE);
		assertEnemies(false, beast, WOLF, WAR);
		assertEnemies(false, beast, beast, WAR);
	}

	@Test
	void goblinsFightOtherPeoplesUnlessAtPeace() {
		assertEnemies(true, GOBLIN, DWARF, UNKNOWN);
		assertEnemies(true, TROLL, HUMAN, UNKNOWN);
		assertEnemies(false, GOBLIN, DWARF, PEACE);
		assertEnemies(false, GOBLIN, TROLL, UNKNOWN);
	}

	@Test
	void soldiersFightOnlyTheirCivilizationsEnemies() {
		Member soldier = new Member(Role.SOLDIER, 1);
		assertEnemies(true, soldier, HUMAN, WAR);
		assertEnemies(false, soldier, HUMAN, UNKNOWN);
		assertEnemies(false, soldier, DWARF, WAR);
		assertEnemies(true, soldier, GOBLIN, UNKNOWN);
	}

	@Test
	void banditsFightEveryoneOutsideTheirGang() {
		Member bandit = new Member(Role.BANDIT, 50);
		assertEnemies(true, bandit, DWARF, PEACE);
		assertEnemies(true, bandit, GOBLIN, PEACE);
		assertEnemies(true, bandit, new Member(Role.BANDIT, 51), PEACE);
		assertEnemies(true, bandit, new Member(Role.CITIZEN, Allegiance.NO_CIV), PEACE);
		assertEnemies(false, bandit, new Member(Role.BANDIT, 50), WAR);
		assertEnemies(false, bandit, WOLF, PEACE);
		assertTrue(Morale.shouldSurrender(Role.BANDIT, 1, 0.1));
	}

	@Test
	void otherPeoplesFightOnlyAtWar() {
		assertEnemies(false, DWARF, HUMAN, UNKNOWN);
		assertEnemies(true, DWARF, HUMAN, WAR);
		assertEnemies(false, DWARF, new Member(Role.CITIZEN, 1), WAR);
	}

	@Test
	void creaturesWithoutACivilizationFallBackToTheirPeople() {
		Member strayGoblin = new Member(Role.GOBLIN, Allegiance.NO_CIV);
		Member strayDwarf = new Member(Role.CITIZEN, Allegiance.NO_CIV);
		assertEnemies(true, strayGoblin, strayDwarf, PEACE);
		assertEnemies(false, strayGoblin, GOBLIN, WAR);
	}

	@Test
	void onlyGuardsAndUndeadChaseKobolds() {
		Member kobold = new Member(Role.KOBOLD, Allegiance.NO_CIV);
		assertEnemies(true, kobold, new Member(Role.GUARD, 1), PEACE);
		assertEnemies(true, kobold, ZOMBIE, PEACE);
		assertEnemies(false, kobold, DWARF, UNKNOWN);
		assertEnemies(false, kobold, GOBLIN, UNKNOWN);
	}

	@Test
	void squadsBreakWhenMostAreDead() {
		assertFalse(Morale.shouldFlee(Role.GOBLIN, 6, 3, 1));
		assertTrue(Morale.shouldFlee(Role.GOBLIN, 6, 2, 1));
		assertFalse(Morale.shouldFlee(Role.TROLL, 6, 1, 0.1));
		assertFalse(Morale.shouldFlee(Role.UNDEAD, 6, 1, 0.1));
	}

	@Test
	void loneFightersRunOnlyWhenBadlyHurt() {
		assertFalse(Morale.shouldFlee(Role.GOBLIN, 1, 1, 0.8));
		assertTrue(Morale.shouldFlee(Role.GOBLIN, 1, 1, 0.3));
	}

	@Test
	void predatorsPreferTheLoneAndTheHurt() {
		assertTrue(Hunting.willAttackPerson(1, 1, 1, false));
		assertFalse(Hunting.willAttackPerson(4, 3, 1, false));
		assertTrue(Hunting.willAttackPerson(4, 3, 0.4, false));
		assertFalse(Hunting.willAttackPerson(1, 3, 0.4, false));
		assertTrue(Hunting.willAttackPerson(1, 3, 1, true));
	}

	@Test
	void agitationBuildsAndFades() {
		Agitation region = new Agitation(0, 0);
		region.disturb(120, 0);
		assertTrue(region.isAgitated(0));
		assertEquals(70, region.levelAt(24_000), 1e-9);
		assertFalse(region.isAgitated(24_000));
		assertEquals(0, region.levelAt(240_000), 1e-9);
	}

	@Test
	void onlyLoneAndNearlyDeadFightersSurrender() {
		assertTrue(Morale.shouldSurrender(Role.GOBLIN, 1, 0.1));
		assertFalse(Morale.shouldSurrender(Role.GOBLIN, 2, 0.1));
		assertFalse(Morale.shouldSurrender(Role.GOBLIN, 1, 0.3));
		assertFalse(Morale.shouldSurrender(Role.TROLL, 1, 0.1));
		assertFalse(Morale.shouldSurrender(Role.PREDATOR, 1, 0.1));
		// Otherwise beating up a villager and letting it go would earn standing.
		assertFalse(Morale.shouldSurrender(Role.CITIZEN, 1, 0.1));
	}

	@Test
	void standingStaysInBoundsAndHasRanks() {
		Reputation reputation = Reputation.EMPTY;
		assertEquals(Reputation.Rank.STRANGER, reputation.rank(1));
		reputation = reputation.change(1, Reputation.Deed.ASSAULT.change()).change(1, Reputation.Deed.MURDER.change());
		assertEquals(Reputation.Rank.ENEMY, reputation.rank(1));
		assertEquals(Reputation.Rank.STRANGER, reputation.rank(2));
		assertEquals(Reputation.Rank.DISTRUSTED, reputation.change(1, 1).rank(1));
		assertEquals(-100, reputation.change(1, -1000).score(1));
		assertEquals(Reputation.Rank.HONORED, reputation.change(1, 1000).rank(1));
	}

	@Test
	void levelsFollowTheDwarfFortressCurve() {
		int[] expected = {0, 500, 1_100, 1_800, 2_600, 3_500, 4_500, 5_600, 6_800, 8_100, 9_500,
			11_000, 12_600, 14_300, 16_100, 18_000, 20_000, 22_100, 24_300, 26_600, 29_000};
		for (int level = 0; level < expected.length; level++) {
			assertEquals(expected[level], SkillLevels.experienceFor(level));
			assertEquals(level, SkillLevels.levelAt(expected[level]));
		}
		assertEquals(0, SkillLevels.levelAt(499));
		assertEquals("Legendary", SkillLevels.nameOf(15));
		assertEquals("Legendary+5", SkillLevels.nameOf(20));
	}

	@Test
	void practiceRaisesOneSkillAndBonusStopsAtLegendary() {
		SkillSheet sheet = SkillSheet.EMPTY.practice(Skill.AXEMAN, 500);
		assertEquals(1, sheet.level(Skill.AXEMAN));
		assertEquals(0, sheet.level(Skill.SWORDSMAN));
		assertEquals(0, SkillSheet.EMPTY.bonus(Skill.AXEMAN));
		assertEquals(0.25, Skill.AXEMAN.bonus(15), 1e-9);
		assertEquals(0.25, Skill.AXEMAN.bonus(20), 1e-9);
		assertEquals(sheet, new SkillSheet(sheet.asMap()));
	}

	@Test
	void peopleJoinThoseTheyTrust() {
		assertEquals(Fellowship.Answer.STRANGER, Fellowship.ask(0, 0, true, false));
		assertEquals(Fellowship.Answer.JOINS, Fellowship.ask(Fellowship.TRUSTED, 1, true, false));
		assertEquals(Fellowship.Answer.PARTY_FULL, Fellowship.ask(Fellowship.TRUSTED, 2, true, false));
		assertEquals(Fellowship.Answer.JOINS, Fellowship.ask(100, 2, true, false));
		assertEquals(Fellowship.Answer.PARTY_FULL, Fellowship.ask(100, 3, true, false));
		assertEquals(Fellowship.Answer.HAS_DUTIES, Fellowship.ask(100, 0, true, true));
		assertEquals(Fellowship.Answer.TOO_YOUNG, Fellowship.ask(100, 0, false, false));
	}

	@Test
	void exportedSkillsCarryOver() {
		HistoricalFigure veteran = new HistoricalFigure(1, "urist", "DWARF", "MALE", 1, 1, -1, "", false, false, List.of(),
			List.of(), List.of(), List.of(), List.of(new HistoricalFigure.Skill("HAMMER", 1100),
				new HistoricalFigure.Skill("MACE", 500), new HistoricalFigure.Skill("MINING", 14500)),
			List.of(), List.of(), Fields.EMPTY);
		SkillSheet sheet = SkillSheet.of(veteran);
		assertEquals(2, sheet.level(Skill.MACEMAN));
		assertEquals(Map.of(Skill.MACEMAN, 1100, Skill.MINER, 14500), sheet.asMap());
		assertEquals("mason", Goods.tradeOf(veteran), "The export gives no job, but this is a miner");
	}

	@Test
	void everySkillExplainsItself() {
		assertEquals("25% faster digging with a pickaxe.", Skill.MINER.effect(SkillLevels.LEGENDARY));
		assertEquals("2% faster digging with a pickaxe.", Skill.MINER.effect(1));
		for (Skill skill : Skill.values()) {
			assertTrue(skill.effect(5).contains("%") && skill.practice().endsWith("."), skill.title());
		}
	}

	@Test
	void workedGroundIsRememberedByPlace() {
		WorkedGround ground = new WorkedGround();
		ground.mark(-1, -60, 17);
		ground.mark(3, 100, 4);
		WorkedGround loaded = new WorkedGround(ground.save());
		assertTrue(loaded.isMarked(-1, -60, 17) && loaded.isMarked(3, 100, 4));
		assertFalse(loaded.isMarked(-1, -44, 17) || loaded.isMarked(3, 101, 4));
		loaded.clear(3, 100, 4);
		assertFalse(loaded.isMarked(3, 100, 4));
		assertEquals(1, loaded.save().size());
	}
}
