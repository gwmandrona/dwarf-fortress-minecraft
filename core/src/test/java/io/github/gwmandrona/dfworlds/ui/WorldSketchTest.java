package io.github.gwmandrona.dfworlds.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorldSketchTest {
	@Test
	void drawsTheSampleWorldAndSurvivesSending(@TempDir Path empty) {
		DfWorld world = new ExportLibrary(empty).load("sample");
		WorldSketch sketch = WorldSketch.of(world, new DfTerrain(world, 1));
		assertEquals(world.width() * 256 / sketch.blocksPerPixel(), sketch.width());
		assertTrue(Arrays.stream(sketch.pixels()).distinct().count() > 50, "land and sea should differ");
		byte[] packed = sketch.pack();
		assertTrue(packed.length < 1 << 20, "too big to send: " + packed.length);
		WorldSketch copy = WorldSketch.unpack(packed);
		assertArrayEquals(sketch.pixels(), copy.pixels());
		assertEquals(sketch.originX(), copy.originX());
		assertEquals(sketch.blocksPerPixel(), copy.blocksPerPixel());
	}

	@Test
	void refusesSizesNoWorldHas() {
		assertThrows(UncheckedIOException.class, () -> WorldSketch.unpack(new WorldSketch(5000, 1, 16, 0, 0, new int[5000]).pack()));
	}
}
