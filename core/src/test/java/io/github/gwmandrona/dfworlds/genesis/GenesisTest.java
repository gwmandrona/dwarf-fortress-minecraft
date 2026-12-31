package io.github.gwmandrona.dfworlds.genesis;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.dungeon.Dungeon;
import io.github.gwmandrona.dfworlds.dungeon.Lore;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.guild.Craft;
import io.github.gwmandrona.dfworlds.guild.Guilds;
import io.github.gwmandrona.dfworlds.living.Chronicler;
import io.github.gwmandrona.dfworlds.living.Families;
import io.github.gwmandrona.dfworlds.living.Shield;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.scar.Battles;
import io.github.gwmandrona.dfworlds.season.Calendar;
import io.github.gwmandrona.dfworlds.season.Festival;
import io.github.gwmandrona.dfworlds.season.Season;
import io.github.gwmandrona.dfworlds.story.*;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GenesisTest {
	/** Enough to meet cold and warm, wet and dry worlds. All of a hundred were tried when this was written. */
	private static final int WORLDS = 12;
	private static final List<DfWorld> MADE = LongStream.range(0, WORLDS).parallel().mapToObj(Genesis::make).toList();

	@TempDir
	Path folder;

	@Test
	void theSameNumberMakesTheSameWorld() {
		assertEquals(told(MADE.getFirst()), told(Genesis.make(0)));
		assertEquals(WORLDS, MADE.stream().map(DfWorld::name).distinct().count(), "Runes, brews and beasts follow from the name, so no two worlds may share one");
	}

	private static List<Object> told(DfWorld world) {
		return List.of(world.name(), world.englishName(), world.tiles(), world.sites().stream().map(String::valueOf).toList(), world.figures().stream().map(String::valueOf).toList(),
			world.entities().stream().map(String::valueOf).toList(), world.events().stream().map(String::valueOf).toList(), world.eventCollections().stream().map(String::valueOf).toList());
	}

	@Test
	void theLandHasEverythingThatLandCanHave() {
		for (DfWorld world : MADE) {
			String where = world.englishName();
			long land = world.tiles().stream().filter(t -> t.elevation() >= Lands.SHORE).count(), high = world.tiles().stream().filter(t -> t.elevation() >= Lands.MOUNTAIN).count(), all = world.tiles().size();
			assertTrue(land > all * 0.4 && land < all * 0.65, where + ": " + land + " tiles of land");
			assertTrue(high > land * 0.07, where + ": " + high + " tiles of mountains");
			assertTrue(world.mountainPeaks().stream().anyMatch(MountainPeak::volcano), where);
			assertTrue(world.tiles().stream().anyMatch(t -> t.elevation() >= Lands.SHORE && t.evilness() >= 66), where);
			assertTrue(world.tiles().stream().anyMatch(t -> t.elevation() >= Lands.SHORE && t.evilness() < 33), where);
			assertTrue(world.tiles().stream().map(t -> t.biome().name().split("_")[0]).distinct().count() >= 7, where);
			assertEquals(all, world.regions().stream().mapToInt(r -> r.tiles().size()).sum(), where + ": every tile belongs to one region");
			new DfTerrain(world, 1).column(0, 0);
		}
	}

	@Test
	void riversRunDownhillToWater() {
		for (DfWorld world : MADE) {
			assertTrue(world.rivers().size() >= 8, world.englishName());
			Set<Coord> wet = world.rivers().stream().flatMap(r -> r.path().stream()).map(p -> new Coord(p.x(), p.y())).collect(Collectors.toSet());
			for (River river : world.rivers()) {
				int before = Integer.MAX_VALUE;
				for (River.Point point : river.path()) {
					assertTrue(point.elevation() <= before, river.name() + " runs uphill");
					before = point.elevation();
				}
				WorldTile end = world.tile(river.end().x(), river.end().y());
				assertTrue(end.elevation() < Lands.SHORE || wet.contains(river.end()), river.name() + " ends on dry land");
			}
		}
	}

	@Test
	void everybodyBelongsSomewhere() {
		for (DfWorld world : MADE) {
			Set<Coord> taken = new HashSet<>();
			for (Site site : world.sites()) {
				WorldTile tile = world.tile(site.coord().x(), site.coord().y());
				assertTrue(tile.elevation() >= Lands.SHORE && !tile.lake(), site + " stands in water");
				assertTrue(taken.add(site.coord()), site + " shares its tile");
				assertTrue(site.ownerId() < 0 || world.entity(site.ownerId()) != null, site.toString());
			}
			for (HistoricalFigure figure : world.figures()) {
				for (var link : figure.figureLinks()) assertNotNull(world.figure(link.figureId()), figure.toString());
				for (var link : figure.entityLinks()) assertNotNull(world.entity(link.entityId()), figure.toString());
				for (var link : figure.siteLinks()) assertNotNull(world.site(link.siteId()), figure.toString());
				assertTrue(figure.deathYear() == -1 || figure.deathYear() >= figure.birthYear(), figure.toString());
			}
			for (EventCollection affair : world.eventCollections()) for (int id : affair.eventIds()) assertNotNull(world.event(id), affair.toString());
			History history = new History(world);
			Teller teller = new Teller(history);
			for (HistoricalEvent event : world.events()) {
				teller.tell(event).ifPresent(line -> assertFalse(line.contains("unknown people") || line.contains("someone forgotten") || line.contains("nameless place"), line + " " + event));
			}
		}
	}

	/** Children are born to people who are old enough, and nobody marries themselves. */
	@Test
	void familiesMakeSense() {
		for (DfWorld world : MADE) for (HistoricalFigure figure : world.figures()) for (var link : figure.figureLinks()) {
			HistoricalFigure other = world.figure(link.figureId());
			assertNotEquals(figure.id(), other.id());
			if (link.type().equals("child") && other.birthYear() > 0) assertTrue(other.birthYear() - figure.birthYear() >= 16, figure + " had " + other);
			if (link.type().equals("spouse")) assertTrue(other.figureLinks().stream().anyMatch(l -> l.figureId() == figure.id()), figure + " and " + other);
		}
	}

	@Test
	void thereIsEnoughToDo() {
		for (DfWorld world : MADE) {
			String where = world.englishName();
			History history = new History(world);
			assertTrue(Battles.exported(world).size() >= 8, where);
			for (Craft craft : Craft.values()) assertTrue(Guilds.of(history).all().stream().filter(g -> g.craft() == craft).count() >= 2, where + ": " + craft);
			for (String type : List.of("tomb", "vault", "labyrinth", "lair")) {
				assertTrue(world.sites().stream().filter(s -> s.type().equals(type)).anyMatch(s -> Dungeon.makeOf(s) != null), where + ": " + type);
			}
			assertTrue(world.sites().stream().filter(s -> s.type().equals("tomb")).anyMatch(s -> Lore.burials(history, s.id()).size() >= 2), where);
			assertTrue(world.sites().stream().filter(s -> s.type().equals("vault")).allMatch(s -> Lore.keeperOf(history, s).isPresent()), where);
			assertTrue(world.sites().stream().filter(s -> SiteFate.of(history, s).kind().ruined()).count() >= 2, where);
			assertTrue(world.figures().stream().filter(f -> f.isAlive() && Beasts.isBeast(f)).count() >= 8, where);
			assertTrue(world.writtenContents().size() >= 120, where);
		}
	}

	/** Centuries went by before the player came, and one can tell. */
	@Test
	void thePastIsLongAndRich() {
		for (DfWorld world : MADE) {
			String where = world.englishName();
			assertTrue(world.currentYear() >= 200, where);
			assertTrue(world.eras().size() >= 3 && world.eras().stream().map(Era::name).distinct().count() == world.eras().size(), where + ": " + world.eras());
			assertTrue(world.sites().stream().filter(s -> s.ownerId() < 0 && Set.of("town", "fortress", "mountain halls", "dark fortress", "tower", "hamlet", "hillocks", "dark pits", "forest retreat").contains(s.type())).count() >= 10, where);
			assertTrue(world.eventCollections().stream().filter(c -> c.type().equals("war")).count() >= 20, where);
			assertTrue(world.eventCollections().stream().filter(c -> c.type().equals("battle")).count() >= 60, where);
			assertTrue(world.eventCollections().stream().filter(c -> c.type().equals("beast attack")).count() >= 10, where);
			List<HistoricalFigure> alive = world.figures().stream().filter(HistoricalFigure::isAlive).toList();
			assertTrue(alive.stream().anyMatch(Curses::isVampire), where);
			assertTrue(alive.stream().anyMatch(f -> f.fields().all("interaction_knowledge").contains("SECRET_1")), where);
			assertTrue(alive.stream().filter(f -> f.relationships().stream().anyMatch(r -> r.type().equals(Families.FEUD_TIE))).count() >= 5, where);
			assertTrue(world.artifacts().size() >= 40, where);
		}
	}

	/** Nobody rules from the grave, or keeps a treasure there without a tomb, and no parent outlives reason. */
	@Test
	void theDeadHoldNothing() {
		for (DfWorld world : MADE) {
			for (Entity entity : world.entities()) if (Set.of("civilization", "sitegovernment").contains(entity.type())) for (Entity.Assignment holder : entity.assignments()) assertTrue(holder.figureId() < 0 || world.figure(holder.figureId()).isAlive(), entity.name());
			for (HistoricalFigure figure : world.figures()) for (var link : figure.figureLinks()) if (link.type().equals("child") && !figure.isAlive()) {
				assertTrue(world.figure(link.figureId()).birthYear() <= figure.deathYear() + 1, figure + " had a child after death");
			}
		}
	}

	/** What a people celebrates did happen, to them, and on that day of the year. */
	@Test
	void holidaysRememberSomething() {
		for (DfWorld world : MADE) {
			Calendar calendar = new Calendar(world);
			int kept = 0;
			for (Entity entity : world.entities()) for (Season season : Season.values()) {
				Festival festival = calendar.festival(1, entity.id(), entity.race(), world.currentYear(), season);
				if (festival.origin() < 0) continue;
				HistoricalEvent event = world.event(festival.origin());
				assertEquals(season, Season.of(event.seconds72() / 100_800));
				assertTrue(new Teller(new History(world)).tell(event).isPresent(), event.toString());
				kept++;
			}
			assertTrue(kept >= 8, world.englishName() + ": " + kept);
		}
	}

	/** The history of a world goes on from where this one ends. */
	@Test
	void lifeGoesOn() {
		Chronicler chronicler = new Chronicler(MADE.getFirst(), List.of(), 5);
		int events = 0;
		for (int season = 0; season < 20; season++) events += chronicler.pass(Shield.NONE, List.of()).size();
		assertTrue(events > 100, events + " events in five years");
	}

	@Test
	void aSavedWorldIsTheSame() throws IOException {
		DfWorld world = MADE.get(1);
		Path file = folder.resolve("world.bin");
		WorldFile.write(file, "new/1/1", world);
		assertEquals("new/1/1", WorldFile.nameOf(file));
		DfWorld again = WorldFile.read(file);
		assertEquals(told(world), told(again));
		assertEquals(world.creatures().stream().map(c -> c.id() + new TreeSet<>(c.flags())).toList(), again.creatures().stream().map(c -> c.id() + new TreeSet<>(c.flags())).toList());
		assertEquals(world.rivers(), again.rivers());
		assertEquals(world.undergroundRegions(), again.undergroundRegions());
		assertEquals(world.artifacts().stream().map(String::valueOf).toList(), again.artifacts().stream().map(String::valueOf).toList());
		assertEquals(List.copyOf(world.writtenContents()), List.copyOf(again.writtenContents()));
		assertEquals(world.eras(), again.eras());
		assertTrue(Files.size(file) < 2_000_000, Files.size(file) + " bytes");
	}

	/** Once the mod makes other worlds than before, a game goes on in the one that it kept. */
	@Test
	void aGameKeepsItsWorld() throws IOException {
		Path game = folder.resolve("game");
		String name = ExportLibrary.newName(1), old = "new/0/1";
		ExportLibrary library = new ExportLibrary(folder.resolve("exports"));
		assertTrue(library.has(name));
		assertFalse(library.has(old));
		library.open(game);
		library.keep(name);
		assertEquals(name, WorldFile.nameOf(game.resolve("dfworlds-world.bin")));

		WorldFile.write(game.resolve("dfworlds-world.bin"), old, MADE.getFirst());
		ExportLibrary later = new ExportLibrary(folder.resolve("exports"));
		assertFalse(later.has(old), "no game is open");
		later.open(game);
		assertTrue(later.has(old));
		assertEquals(MADE.getFirst().name(), later.load(old).name());
		later.open(null);
		assertThrows(java.io.UncheckedIOException.class, () -> new ExportLibrary(folder.resolve("exports")).load(old));
	}
}
