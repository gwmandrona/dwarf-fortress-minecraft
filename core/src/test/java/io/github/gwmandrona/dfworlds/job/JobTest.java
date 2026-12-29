package io.github.gwmandrona.dfworlds.job;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class JobTest {
	private static Openings.Town town(int id, String race, boolean large) {
		return new Openings.Town(id, race, large, true, true, true, false, false, false);
	}

	@Test
	void everyTownLooksForSomebody() {
		for (String race : List.of("DWARF", "HUMAN", "ELF")) {
			for (int id = 0; id < 50; id++) {
				assertEquals(3, Openings.of(town(id, race, false)).size());
				assertEquals(6, Openings.of(town(id, race, true)).size());
				assertEquals(Openings.of(town(id, race, true)), Openings.of(town(id, race, true)));
			}
		}
		assertTrue(Openings.of(town(1, "GOBLIN", true)).isEmpty());
		assertFalse(Openings.of(town(1, "ELF", true)).contains(Job.MINER));
		assertTrue(Openings.of(town(1, "DWARF", false)).contains(Job.MINER));
		Set<Job> all = EnumSet.noneOf(Job.class);
		IntStream.range(0, 50).forEach(id -> all.addAll(Openings.of(town(id, "HUMAN", false))));
		assertEquals(EnumSet.allOf(Job.class), all, "Some job is never wanted");
	}

	@Test
	void needComesFirstAndPaysMore() {
		Openings.Town hungry = new Openings.Town(3, "HUMAN", false, false, false, false, true, false, true);
		assertEquals(EnumSet.of(Job.FARMER, Job.HUNTER, Job.GUARD), EnumSet.copyOf(Openings.of(hungry)));
		assertTrue(Openings.need(Job.FARMER, hungry) > 1 && !Openings.reason(Job.FARMER, hungry).isEmpty());
		assertEquals("", Openings.reason(Job.MINER, hungry));
	}

	@Test
	void everyJobHasWorkOfItsOwn() {
		Set<Kind> first = EnumSet.noneOf(Kind.class);
		for (Job job : Job.values()) {
			for (Rank rank : Rank.values()) {
				for (String race : List.of("DWARF", "HUMAN", "ELF")) {
					for (int seed = 0; seed < 20; seed++) {
						List<Draft> offers = Offers.of(job, rank, town(1, race, true), new Random(seed));
						assertTrue(offers.size() >= 2 && offers.size() <= rank.choices(), job + " has " + offers.size());
						assertEquals(offers.size(), new HashSet<>(offers).size(), "Twice the same");
						assertEquals(rank.compareTo(Rank.EXPERT) >= 0 ? 1 : 0, offers.stream().filter(Draft::special).count());
						offers.forEach(o -> assertTrue(o.count() > 0 && o.labor() > 0 && !o.text().isEmpty()));
						first.add(offers.getFirst().kind());
					}
				}
			}
		}
		assertEquals(8, first.size(), "Two jobs begin with the same kind of work");
	}

	@Test
	void ranksComeWithWork() {
		assertEquals(Rank.APPRENTICE, Rank.of(4));
		assertEquals(Rank.JOURNEYMAN, Rank.of(5));
		assertEquals(Rank.MASTER, Rank.of(1000));
		assertEquals(null, Rank.MASTER.next());
		assertEquals(2, Rank.slots(Rank.EXPERT));
		assertEquals(3, Rank.slots(Rank.MASTER));
	}

	@Test
	void goodsPayMoreThanInAHallButNotTooMuch() {
		Draft iron = new Draft(Kind.BRING, "iron_ingot", 20, 12, false, "", "");
		int pay = Pay.of(iron, 4, Rank.APPRENTICE, 1);
		assertTrue(pay > 80 / 3 && pay <= 80, "It pays " + pay);
		assertTrue(Pay.of(iron, 4, Rank.MASTER, 1.5) <= 80 * 1.1);
		Draft patrol = new Draft(Kind.PATROL, "", 4, 45, false, "", "");
		assertEquals(45, Pay.of(patrol, 0, Rank.APPRENTICE, 1));
		assertEquals(79, Pay.of(patrol, 0, Rank.MASTER, 1));
		assertEquals(15 + 3 * 7, Pay.errand(15, 399, 7));
		assertEquals(0, Pay.forQuality(50, 0));
		assertEquals(50, Pay.forQuality(50, 5));
		assertEquals(30, Pay.forService(40, 3, 4));
	}

	@Test
	void guestsCanBeUnderstood() {
		for (String race : List.of("DWARF", "HUMAN", "ELF")) {
			List<Menu.Dish> menu = Menu.of(race);
			assertTrue(menu.size() >= 4 && menu.size() <= 8, "The talk screen has room for eight and a farewell");
			Set<String> hints = new HashSet<>();
			menu.forEach(d -> d.hints().forEach(h -> assertTrue(hints.add(h))));
			Set<Integer> usual = new HashSet<>();
			IntStream.range(0, 100).forEach(f -> usual.add(Menu.usual(f, menu.size())));
			assertEquals(menu.size(), usual.size(), "Nobody ever wants some of it");
		}
	}

	@Test
	void outlawsHaveNamesAndCrimes() {
		for (int seed = 0; seed < 50; seed++) {
			Outlaw outlaw = Outlaw.of(new Random(seed));
			assertFalse(outlaw.crime().formatted("Urist").contains("%"));
			assertTrue(outlaw.crime().contains("%s"));
		}
	}
}
