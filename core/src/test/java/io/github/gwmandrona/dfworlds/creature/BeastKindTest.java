package io.github.gwmandrona.dfworlds.creature;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BeastKindTest {
	@Test
	void beastsGetAReadableTitle() {
		assertEquals("bronze colossus", BeastKind.of("COLOSSUS_BRONZE").title());
		assertEquals("dragon", BeastKind.of("dragon").title());
		assertEquals("roc", BeastKind.of("BIRD_ROC").title());
		assertEquals("night creature", BeastKind.of("NIGHT_CREATURE_31").title());
		assertEquals("forgotten beast", BeastKind.of("FORGOTTEN_BEAST_12").title());
	}
}
