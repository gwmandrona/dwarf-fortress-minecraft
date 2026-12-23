package io.github.gwmandrona.dfworlds.creature;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class BeastKindTest {
	@Test
	void knownBeastsHaveTheirPowers() {
		assertTrue(BeastKind.of("DRAGON", 1).has(BeastKind.Power.FIRE_BREATH));
		assertTrue(BeastKind.of("dragon", 1).has(BeastKind.Power.FIREPROOF));
		assertTrue(BeastKind.of("COLOSSUS_BRONZE", 1).has(BeastKind.Power.ARROWPROOF));
		assertEquals(BeastKind.Body.GIANT, BeastKind.of("ETTIN", 1).body());
		assertTrue(BeastKind.of("DEMON_1", 1).has(BeastKind.Power.FIRE_BREATH));
	}

	@Test
	void forgottenBeastsDifferButStayTheSame() {
		assertEquals(BeastKind.of("FORGOTTEN_BEAST_4", 7), BeastKind.of("FORGOTTEN_BEAST_4", 7));
		assertFalse(BeastKind.of("FORGOTTEN_BEAST_4", 7).powers().equals(BeastKind.of("FORGOTTEN_BEAST_4", 8).powers()));
	}

	@Test
	void unknownBeastsGetAReadableTitle() {
		assertEquals("night creature", BeastKind.of("NIGHT_CREATURE_31", 1).title());
		assertEquals("roc", BeastKind.of("ROC", 1).title());
	}
}
