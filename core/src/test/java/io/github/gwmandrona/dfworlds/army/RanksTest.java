package io.github.gwmandrona.dfworlds.army;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RanksTest {
	@Test
	void aFewSoldiersStandForManyPeople() {
		assertEquals(6, Ranks.bodies(1));
		assertEquals(8, Ranks.bodies(30));
		assertEquals(12, Ranks.bodies(5000));
		assertEquals(60, Ranks.left(120, 12, 6));
		assertEquals(1, Ranks.left(120, 12, 12));
		assertTrue(Ranks.isBroken(35, 100));
		assertFalse(Ranks.isBroken(36, 100));
	}

	@Test
	void scoutsAndWarningsCountOnlySoMuch() {
		assertEquals(125, Ranks.scouted(100));
		assertEquals(100, Ranks.scouted(Ranks.foreseen(100)));
		assertEquals(150, Ranks.scouted(Ranks.scouted(Ranks.scouted(100))));
		assertEquals(50, Ranks.foreseen(Ranks.foreseen(Ranks.foreseen(100))));
	}

	@Test
	void thoseWhoDidMoreArePaidMore() {
		assertTrue(Ranks.pay(3, false) > Ranks.pay(0, false) && Ranks.pay(0, true) > Ranks.pay(0, false));
		assertEquals(32, Ranks.pay(100, true));
		assertEquals("some 40 strong", Ranks.describe(45, 50));
		assertEquals("a small band, and we were more", Ranks.describe(12, 50));
	}
}
