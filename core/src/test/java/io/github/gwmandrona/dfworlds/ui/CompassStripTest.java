package io.github.gwmandrona.dfworlds.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CompassStripTest {
	private static final double SOUTH = 0, WEST = 90, NORTH = 180, EAST = -90;

	@Test
	void whatIsAheadIsInTheMiddle() {
		assertEquals(0, CompassStrip.turn(SOUTH, 0, 10), 1e-9);
		assertEquals(0, CompassStrip.turn(WEST, -10, 0), 1e-9);
		assertEquals(0, CompassStrip.turn(EAST, 10, 0), 1e-9);
		assertEquals(0, Math.abs(CompassStrip.turn(NORTH, 0, -10)), 1e-9);
		// Minecraft lets the number grow as a player keeps turning.
		assertEquals(0, CompassStrip.turn(EAST - 720, 10, 0), 1e-9);
	}

	@Test
	void rightIsPositive() {
		assertEquals(90, CompassStrip.turn(NORTH, 10, 0), 1e-9);
		assertEquals(-45, CompassStrip.turn(NORTH, -10, -10), 1e-9);
		assertEquals(50, CompassStrip.offset(45, 100));
	}

	@Test
	void whatIsBehindStaysAtTheNearerEnd() {
		assertEquals(100, CompassStrip.offset(CompassStrip.turn(NORTH, 1, 10), 100));
		assertEquals(-100, CompassStrip.offset(CompassStrip.turn(NORTH, -1, 10), 100));
		assertTrue(CompassStrip.isBeside(-91));
		assertFalse(CompassStrip.isBeside(89));
	}
}
