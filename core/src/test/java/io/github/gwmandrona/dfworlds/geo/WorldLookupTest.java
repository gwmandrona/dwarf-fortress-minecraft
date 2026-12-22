package io.github.gwmandrona.dfworlds.geo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Site;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

class WorldLookupTest {
	private final DfWorld world = new ExportLibrary(Path.of("missing")).load(ExportLibrary.SAMPLE);
	private final WorldLookup lookup = new WorldLookup(world);

	private Entity civilization(String race) {
		return world.entities().stream().filter(e -> e.type().equals("civilization") && e.race().equals(race)).findFirst().orElseThrow();
	}

	@Test
	void convertsBothWays() {
		WorldScale scale = lookup.scale();
		assertEquals(new Coord(16, 16), scale.tileAt(0, 0));
		assertEquals(new Coord(15, 15), scale.tileAt(-1, -1));
		for (int tile = 0; tile < 33; tile++) {
			assertEquals(new Coord(tile, tile), scale.tileAt(scale.blockX(tile), scale.blockZ(tile)));
			assertEquals(tile + 0.5, scale.tileX(scale.blockX(tile) + 128));
		}
	}

	@Test
	void sitesLineUpWithChunksAndTheirTile() {
		for (Site site : world.sites()) {
			WorldScale.Area area = lookup.scale().areaOf(site);
			assertEquals(0, Math.floorMod(area.minX(), 16));
			assertEquals(15, Math.floorMod(area.maxZ(), 16));
			assertEquals(site.coord(), lookup.scale().tileAt(area.minX(), area.minZ()));
			assertEquals(site.coord(), lookup.scale().tileAt(area.maxX(), area.maxZ()));
			assertEquals(site, lookup.nearestSite((area.minX() + area.maxX()) / 2, (area.minZ() + area.maxZ()) / 2));
		}
	}

	@Test
	void findsRegionsAndCivilizations() {
		assertNotNull(lookup.regionAt(0, 0));
		assertNull(lookup.regionAt(1_000_000, 0));
		Site fortress = world.sites().stream().filter(site -> site.type().equals("fortress")).findFirst().orElseThrow();
		assertEquals(civilization("DWARF"), lookup.civilizationOf(fortress));
		Site ruin = world.sites().stream().filter(site -> site.civId() != -1 && site.ownerId() == -1).findFirst().orElseThrow();
		assertNull(lookup.civilizationOf(ruin));
	}

	@Test
	void knowsWhoIsAtWar() {
		Entity goblins = civilization("GOBLIN");
		assertEquals(WorldLookup.Relation.AT_WAR, lookup.relation(goblins, civilization("DWARF")));
		assertEquals(WorldLookup.Relation.AT_WAR, lookup.relation(civilization("DWARF"), goblins));
		assertEquals(WorldLookup.Relation.AT_PEACE, lookup.relation(goblins, civilization("HUMAN")));
		assertEquals(WorldLookup.Relation.UNKNOWN, lookup.relation(goblins, civilization("ELF")));
	}
}
