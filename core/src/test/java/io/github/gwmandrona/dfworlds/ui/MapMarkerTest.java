package io.github.gwmandrona.dfworlds.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MapMarkerTest {
	@Test
	void namesAreTidiedBeforeSaving() {
		assertEquals("Old mine", MapMarker.clean("  Old mine\n"));
		assertEquals("Marker", MapMarker.clean(" \t "));
		assertEquals("cred", MapMarker.clean("\u00a7cred"));
		assertEquals("a".repeat(MapMarker.LONGEST_NAME), MapMarker.clean("a".repeat(99)));
		// Two chars each, and never cut in half.
		assertEquals("\ud83d\udc80".repeat(MapMarker.LONGEST_NAME), MapMarker.clean("\ud83d\udc80".repeat(99)));
	}
}
