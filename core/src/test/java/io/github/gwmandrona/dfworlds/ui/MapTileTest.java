package io.github.gwmandrona.dfworlds.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class MapTileTest {
	@Test
	void surviveSaving() throws IOException {
		MapTile tile = new MapTile();
		assertTrue(tile.set(-1, 300, (byte) -7));
		assertFalse(tile.set(-1, 300, (byte) -7));
		byte[] packed = tile.pack();
		MapTile loaded = MapTile.unpack(packed);
		assertEquals(-7, loaded.get(255, 44));
		assertEquals(0, loaded.get(254, 44));
		assertThrows(IOException.class, () -> MapTile.unpack(Arrays.copyOf(packed, packed.length / 2)));
	}

	@Test
	void tilesMeetAtZero() {
		assertEquals(-1, MapTile.indexOf(-1));
		assertEquals(0, MapTile.indexOf(255));
		assertEquals(-2, MapTile.indexOf(-257));
	}
}
