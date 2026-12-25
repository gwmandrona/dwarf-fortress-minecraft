package io.github.gwmandrona.dfworlds.creature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BeastKindTest {
	@Test
	void knownBeastsHaveTheirPowers() {
		assertTrue(BeastKind.of("DRAGON").has(BeastKind.Power.FIRE_BREATH));
		assertTrue(BeastKind.of("dragon").has(BeastKind.Power.FIREPROOF));
		assertTrue(BeastKind.of("COLOSSUS_BRONZE").has(BeastKind.Power.ARROWPROOF));
		assertEquals(BeastKind.Body.GIANT, BeastKind.of("ETTIN").body());
	}

	@Test
	void unknownBeastsGetAReadableTitle() {
		assertEquals("night creature", BeastKind.of("NIGHT_CREATURE_31").title());
		assertEquals("roc", BeastKind.of("ROC").title());
		assertEquals("forgotten beast", BeastKind.of("FORGOTTEN_BEAST_12").title());
	}
}
