package io.github.gwmandrona.dfworlds.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class WorldCardTest {
	@Test
	void sumsUpAWorld() {
		WorldCard card = WorldCard.of(new ExportLibrary(Path.of("none")).peek(ExportLibrary.SAMPLE));
		assertEquals("The Realm of Beginnings", card.setting().world());
		assertEquals(33 * 256, card.blocks());
		assertTrue(card.peoples().contains("dwarves") && card.setting().towns() > 0 && card.events() > 0, card.toString());
		assertTrue(card.sketch().width() > 100);
	}
}
