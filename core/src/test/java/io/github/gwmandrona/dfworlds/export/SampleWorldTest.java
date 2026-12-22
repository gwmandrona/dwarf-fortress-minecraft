package io.github.gwmandrona.dfworlds.export;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.model.Artifact;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.EventCollection;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Region;
import io.github.gwmandrona.dfworlds.model.River;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.Structure;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SampleWorldTest {
	private static DfWorld world;

	@BeforeAll
	static void load() throws Exception {
		world = ExportReader.readSample();
	}

	private static Site site(String type) {
		return world.sites().stream().filter(site -> site.type().equals(type)).findFirst().orElseThrow();
	}

	@Test
	void readsTheMap() {
		assertEquals(33, world.width());
		assertEquals(33, world.height());
		assertEquals(125, world.currentYear());
		assertEquals("The Realm of Beginnings", world.englishName());
		assertTrue(world.tile(0, 0).biome().isOcean());
		assertEquals(1, world.tiles().stream().filter(tile -> tile.peak() == WorldTile.Peak.VOLCANO).count());
		assertTrue(world.tiles().stream().anyMatch(WorldTile::lake));
		assertTrue(world.tiles().stream().anyMatch(WorldTile::road));
		// Off the map, the nearest edge stands in.
		assertEquals(world.tile(32, 5), world.tile(99, 5));
	}

	@Test
	void riversFollowTheTilesTheyCross() {
		assertFalse(world.rivers().isEmpty());
		for (River river : world.rivers()) {
			assertNotNull(river.end());
			for (River.Point point : river.path()) {
				assertTrue(world.tile(point.x(), point.y()).river());
				assertTrue(world.tile(point.x(), point.y()).riverDirs() != 0);
			}
		}
	}

	@Test
	void everyTileIsInOneRegion() {
		int tiles = 0;
		for (Region region : world.regions()) {
			assertFalse(region.name().isEmpty());
			tiles += region.tiles().size();
			Coord first = region.tiles().getFirst();
			assertEquals(region.type().equals("Mountains"), world.tile(first.x(), first.y()).biome() == Biome.MOUNTAIN);
		}
		assertEquals(33 * 33, tiles);
	}

	@Test
	void joinsBothFilesForSites() {
		Site fortress = site("fortress");
		Entity owner = world.entity(fortress.ownerId());
		assertEquals("sitegovernment", owner.type());
		assertEquals("DWARF", owner.race());
		assertEquals("civilization", world.entity(fortress.civId()).type());
		assertNotNull(fortress.bounds());

		// The type and name come from one file and the residents from the other.
		Structure tavern = fortress.structures().stream().filter(structure -> structure.type().equals("inn tavern")).findFirst().orElseThrow();
		assertFalse(tavern.nativeName().isEmpty());
		assertNotNull(world.figure(tavern.inhabitantIds().getFirst()));
		assertEquals(4, fortress.structures().size());
		assertTrue(world.sites().stream().anyMatch(site -> site.civId() != -1 && site.ownerId() == -1), "there should be ruins");
	}

	@Test
	void joinsBothFilesForFigures() {
		HistoricalFigure god = world.figures().stream().filter(HistoricalFigure::deity).findFirst().orElseThrow();
		assertFalse(god.spheres().isEmpty());

		Entity dwarves = world.entities().stream().filter(e -> e.type().equals("civilization") && e.race().equals("DWARF")).findFirst().orElseThrow();
		Entity.Assignment throne = dwarves.assignments().getFirst();
		HistoricalFigure ruler = world.figure(throne.figureId());
		assertEquals("DWARF", ruler.race());
		assertTrue(ruler.isAlive());
		String title = dwarves.positions().getFirst().titleFor(ruler.sex());
		assertEquals(ruler.sex() == HistoricalFigure.MALE ? "king" : "queen", title);
		assertFalse(ruler.heldArtifactIds().isEmpty());
		assertEquals(ruler.id(), world.artifact(ruler.heldArtifactIds().getFirst()).holderId());

		assertTrue(world.figures().stream().flatMap(figure -> figure.relationships().stream()).anyMatch(r -> r.type().equals("jealous_relationship_grudge")));
		assertTrue(world.figures().stream().anyMatch(figure -> !figure.skills().isEmpty()));
	}

	@Test
	void readsAccentsInTheGamesOwnCharacterSet() {
		assertTrue(world.figures().stream().anyMatch(figure -> figure.name().contains("ö") || figure.name().contains("ê")));
		assertTrue(world.figures().stream().noneMatch(figure -> figure.name().contains("\ufffd")));
	}

	@Test
	void readsUnescapedText() {
		Artifact crown = world.artifacts().stream().filter(artifact -> artifact.itemType().equals("crown")).findFirst().orElseThrow();
		assertEquals("a gold crown set with rubies & pearls", crown.description());
		assertEquals("gold", crown.material());
	}

	@Test
	void keepsBothSpellingsOfEvents() {
		HistoricalEvent death = world.events().stream().filter(event -> event.type().equals("hf died")).findFirst().orElseThrow();
		assertEquals("hist_figure_died", death.plusType());
		assertTrue(death.isType("hist_figure_died"));
		assertEquals(death.fields().getInt("hfid"), death.fields().getInt("victim_hf"));
		HistoricalFigure victim = world.figure(death.fields().firstIntOf("hfid", "victim_hf"));
		assertEquals(death.year(), victim.deathYear());
	}

	@Test
	void battlesBelongToWars() {
		EventCollection battle = world.eventCollections().stream().filter(c -> c.type().equals("battle")).findFirst().orElseThrow();
		EventCollection war = world.eventCollection(battle.parentId());
		assertEquals("war", war.type());
		assertEquals(-1, war.endYear());
		assertTrue(war.childIds().contains(battle.id()));
		assertFalse(battle.eventIds().isEmpty());
		battle.eventIds().forEach(id -> assertNotNull(world.event(id)));
	}
}
