package io.github.gwmandrona.dfworlds.ui;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.History;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TerritoryTest {
	@Test
	void showsOnlyTheLandAPlayerKnows(@TempDir Path empty) {
		DfWorld world = new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
		Territory territory = new Territory(new History(world));
		assertEquals(Borders.NONE, territory.knownBy(Set.of()));
		Borders all = territory.knownBy(world.sites().stream().map(Site::id).collect(Collectors.toSet()));
		assertTrue(all.realms().size() >= 2, "Only " + all.realms());
		assertEquals(all.realms().size(), all.realms().stream().map(Borders.Realm::rgb).distinct().count(), "Two realms look the same");
		long land = Arrays.stream(all.cells()).filter(c -> c >= 0).count();
		assertTrue(land > 0 && land < all.cells().length, "No wilderness left");

		Site town = world.sites().stream().filter(s -> s.type().equals("town") && s.ownerId() >= 0).findFirst().orElseThrow();
		Borders one = territory.knownBy(Set.of(town.id()));
		long known = Arrays.stream(one.cells()).filter(c -> c >= 0).count();
		assertEquals(1, one.realms().size());
		assertTrue(known > 0 && known < land);
		int[] cells = all.cells();
		int name = all.realms().indexOf(one.realms().getFirst());
		int[] alone = one.cells();
		assertTrue(IntStream.range(0, cells.length).anyMatch(i -> alone[i] == 0 && cells[i] >= 0 && cells[i] != name),
			"Unknown neighbors leave a mark on the map");
	}

	@Test
	void drawsLinesOnLandOnly() {
		int land = 0xffb9bd80, sea = 0xffb9bfa8;
		int[] pixels = new int[64];
		Arrays.fill(pixels, land);
		pixels[0] = sea;
		WorldSketch plain = new WorldSketch(8, 8, 16, 4, 4, pixels);
		int[] cells = new int[16];
		for (int i = 0; i < 16; i++) cells[i] = i % 4 < 3 ? 0 : -1;
		Borders borders = Borders.of(4, 4, List.of(new Borders.Realm("Us", 0x2f5d8c)), cells);
		assertArrayEquals(cells, borders.cells());
		int[] drawn = plain.with(borders, 1).pixels();
		assertEquals(sea, drawn[0], "Nobody rules the sea");
		assertEquals(land, drawn[7], "The wilderness has a color");
		assertNotEquals(land, drawn[1]);
		assertNotEquals(drawn[1], drawn[5], "No line where the realm ends");
		assertSame(plain, plain.with(Borders.NONE, 1));
	}
}
