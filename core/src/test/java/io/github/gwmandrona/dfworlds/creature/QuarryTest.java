package io.github.gwmandrona.dfworlds.creature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class QuarryTest {
	@Test
	void aFewMealsDoNoHarmButASlaughterDoes() {
		Quarry land = Quarry.UNTOUCHED;
		for (int i = 0; i < 6; i++) land = land.afterKill(1000);
		assertTrue(land.at(1000) < Quarry.SCARCE);
		for (int i = 0; i < 8; i++) land = land.afterKill(1000);
		assertTrue(land.at(1000) >= Quarry.GONE);
		for (int i = 0; i < 100; i++) land = land.afterKill(1000);
		assertEquals(Quarry.MOST, land.at(1000));
	}

	@Test
	void landRecovers() {
		Quarry land = new Quarry(84, 0);
		int days = Quarry.daysToRecover(84);
		assertTrue(land.at((days - 1) * 24_000L) >= Quarry.SCARCE && land.at(days * 24_000L) <= Quarry.SCARCE);
		assertEquals(0, land.at(24_000L * 30));
		assertEquals(0, Quarry.daysToRecover(10));
	}

	@Test
	void emptinessGrowsWithPressureButNeverIsComplete() {
		assertEquals(0, Quarry.emptiness(0));
		assertTrue(Quarry.emptiness(Quarry.BEAST) > Quarry.emptiness(Quarry.SCARCE));
		assertTrue(Quarry.emptiness(Quarry.MOST) < 1);
	}
}
