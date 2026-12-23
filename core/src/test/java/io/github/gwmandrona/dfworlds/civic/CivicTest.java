package io.github.gwmandrona.dfworlds.civic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Reputation.Deed;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CivicTest {
	private static Docket accused(Deed... deeds) {
		Docket docket = Docket.CLEAN;
		for (Deed deed : deeds) docket = docket.add(new Docket.Charge(deed, 5, 1));
		return docket;
	}

	@Test
	void chargesReadWell() {
		assertEquals("theft", accused(Deed.THEFT).describe());
		assertEquals("theft (2), assault and murder", accused(Deed.THEFT, Deed.ASSAULT, Deed.THEFT, Deed.MURDER).describe());
		assertFalse(Docket.isCrime(Deed.KILLED_SOLDIER));
		assertFalse(Docket.isCrime(Deed.SPARED));
	}

	@Test
	void murderIsNeverForgottenAndMoneyCannotPayForIt() {
		Docket docket = accused(Deed.MURDER);
		for (int i = 0; i < 40; i++) docket = docket.add(new Docket.Charge(Deed.THEFT, 5, i));
		assertTrue(docket.hasMurder());
		assertEquals(12, docket.charges().size());
		assertEquals(0, Sentence.of(docket).fine());
		assertEquals(6, Sentence.of(accused(Deed.THEFT)).fine());
	}

	@Test
	void sentencesStayShortAndLyingMakesThemWorse() {
		Docket worst = accused(Deed.MURDER, Deed.MURDER, Deed.MURDER, Deed.DESECRATION).plead(Docket.Plea.DENIED_AND_CONVICTED);
		assertEquals(new Sentence(0, 3, 8), Sentence.of(worst));
		Docket theft = accused(Deed.THEFT, Deed.THEFT);
		assertTrue(Sentence.of(theft.plead(Docket.Plea.DENIED_AND_CONVICTED)).fine() > Sentence.of(theft.plead(Docket.Plea.ADMITTED)).fine());
	}

	@Test
	void talkingOnesWayOutIsPossibleButNeverCertain() {
		assertTrue(Sentence.doubt(accused(Deed.THEFT), 0.5, 100) <= 0.75);
		assertTrue(Sentence.doubt(accused(Deed.MURDER, Deed.MURDER), 0, -100) >= 0.05);
		assertTrue(Sentence.doubt(accused(Deed.THEFT), 0.4, 0) > Sentence.doubt(accused(Deed.THEFT), 0, 0));
	}

	@Test
	void servingASentenceAlwaysEndsEnmity() {
		Docket docket = accused(Deed.MURDER, Deed.MURDER, Deed.MURDER);
		int after = Sentence.standingAfter(-100, docket);
		assertEquals(Reputation.Rank.DISTRUSTED, new Reputation(java.util.Map.of(1, after)).rank(1));
		assertEquals(32, Sentence.standingAfter(25, accused(Deed.THEFT)));
		assertEquals(60, Sentence.standingAfter(60, Docket.CLEAN));
	}

	@Test
	void demandsLastAWeekAndCanBeReadBack() {
		int content = 0;
		Set<String> items = new HashSet<>();
		for (int ruler = 0; ruler < 40; ruler++) {
			for (long day = 0; day < 70; day++) {
				Demand demand = Demand.on(ruler, "DWARF", day);
				if (demand == null) {
					content++;
					continue;
				}
				items.add(demand.item());
				assertTrue(demand.until() > day && demand.until() - day <= Demand.WEEK, demand + " on day " + day);
				assertEquals(demand, Demand.of(demand.key(), "DWARF"));
				assertEquals(ruler, Demand.rulerOf(demand.key()));
			}
		}
		assertTrue(content > 400 && content < 1000, content + " days without demands");
		assertTrue(items.size() >= 14, "Only " + items);
		assertNull(Demand.of("nonsense", "DWARF"));
	}

	@Test
	void someoneIsBlamedForAFewDaysAfterAMandate() {
		int blamed = 0;
		for (int ruler = 0; ruler < 40; ruler++) {
			for (long day = 0; day < 70; day++) {
				Demand lapsed = Demand.lapsed(ruler, "HUMAN", day);
				if (lapsed == null) continue;
				blamed++;
				assertFalse(lapsed.luxury());
				assertTrue(day >= lapsed.until() && day < lapsed.until() + 3);
				assertTrue(lapsed.until() >= Demand.WEEK, "Punished for something from before the world began");
				assertNotEquals(lapsed, Demand.on(ruler, "HUMAN", day));
				assertTrue(lapsed.blames(5) < 5);
			}
		}
		assertTrue(blamed > 100, "Only " + blamed);
	}

	@Test
	void drinksGoToTheHeadAndWearOff() {
		Tipsiness tipsy = Tipsiness.SOBER;
		assertEquals(Tipsiness.Stage.SOBER, tipsy.stage(5000));
		tipsy = tipsy.drink(3, 5000);
		assertEquals(Tipsiness.Stage.MERRY, tipsy.stage(5000));
		tipsy = tipsy.drink(3, 5010).drink(3, 5020).drink(3, 5030);
		assertEquals(Tipsiness.Stage.FLOORED, tipsy.stage(5030));
		assertEquals(Tipsiness.Stage.DRUNK, tipsy.stage(5030 + 3 * 1200));
		assertEquals(Tipsiness.Stage.SOBER, tipsy.stage(5030 + 12 * 1200));
	}

	/** Barrels name their bottles themselves, so the two lists have to agree. */
	@Test
	void everyBottleInATavernIsADrinkWeKnow() {
		for (String race : List.of("DWARF", "ELF", "GOBLIN", "HUMAN")) {
			Set<String> found = new HashSet<>();
			for (long seed = 0; seed < 200; seed++) {
				Goods.barrel(TownPlan.Use.TAVERN, race, seed).stream().filter(s -> !s.name().isEmpty()).forEach(s -> found.add(s.name()));
			}
			Set<String> sold = new HashSet<>();
			Drink.of(race).forEach(drink -> sold.add(drink.title()));
			assertEquals(sold, found);
		}
	}

	@Test
	void aGoodTalePleasesTheRoom() {
		assertEquals(Crowd.BORED, Crowd.judge(5, 0, 0, Tipsiness.Stage.SOBER));
		assertEquals(Crowd.PLEASED, Crowd.judge(10, 0, 0, Tipsiness.Stage.SOBER));
		assertEquals(Crowd.THRILLED, Crowd.judge(12, 0, 5, Tipsiness.Stage.SOBER));
		assertEquals(Crowd.BORED, Crowd.judge(16, 0, 0, Tipsiness.Stage.FLOORED));
	}

	@Test
	void balladsTellWhatReallyHappened(@TempDir Path folder) {
		DfWorld world = new ExportLibrary(folder).load("sample");
		History history = new History(world);
		Set<String> heard = new HashSet<>();
		boolean elsewhere = false;
		for (Site site : world.sites()) {
			for (long number = 0; number < 12; number++) {
				Ballad ballad = Ballad.of(history, site, number);
				assertEquals(ballad, Ballad.of(history, site, number));
				assertTrue(ballad.verses().size() <= 3 && ballad.opening().endsWith("."), ballad.opening());
				heard.add(ballad.opening());
				for (Ballad.Verse verse : ballad.verses()) {
					assertNotNull(world.event(verse.eventId()));
					elsewhere |= History.id(world.event(verse.eventId()), History.SITE) != site.id();
				}
			}
		}
		assertTrue(heard.size() > 20 && elsewhere);
	}
}
