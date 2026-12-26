package io.github.gwmandrona.dfworlds.faith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.Biome;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.model.Fields;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.model.Structure;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.story.Builder;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Residents;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GodsTest {
	private static final int CIV = 1, ORDER = 2, SITE = 3;
	private static final int SMITH = 10, REAPER = 11, DRAGON = 12, BELIEVER = 20;

	private static HistoricalFigure god(int id, String race, String caste, String... spheres) {
		return new HistoricalFigure(id, "name" + id, race, caste, -1, -1, -1, "standard", !race.equals("DRAGON"), false, List.of(spheres),
			List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), Fields.EMPTY);
	}

	private static HistoricalFigure person(int home, int group, HistoricalFigure.FigureLink... links) {
		return new HistoricalFigure(BELIEVER, "urist", "DWARF", "MALE", 1, 50, -1, "miner", false, false, List.of(),
			List.of(new HistoricalFigure.EntityLink("member", group, 100)),
			home < 0 ? List.of() : List.of(new HistoricalFigure.SiteLink("home", home, -1, -1)), List.of(links), List.of(), List.of(), List.of(), Fields.EMPTY);
	}

	private static HistoricalFigure.FigureLink worships(int god, int strength) {
		return new HistoricalFigure.FigureLink("deity", god, strength);
	}

	private static Entity group(int id, String type, List<Integer> worship) {
		return new Entity(id, "group" + id, "DWARF", type, id == CIV ? List.of() : List.of(new Entity.Link("PARENT", CIV, 100)), List.of(), List.of(),
			List.of(), List.of(), worship, Fields.EMPTY);
	}

	private static Structure temple(int entity, int god, Fields fields) {
		return new Structure(0, "temple", "the hall", "", entity, god, List.of(), fields);
	}

	private static Site site(Structure... structures) {
		return new Site(SITE, "town", "oakhall", new Coord(0, 0), null, CIV, CIV, List.of(structures), Fields.EMPTY);
	}

	private static History history(Site site, List<Entity> entities, HistoricalFigure... figures) {
		DfWorld.Builder w = new DfWorld.Builder();
		w.width = 1;
		w.height = 1;
		w.tiles = List.of(new WorldTile(0, 0, Biome.GRASSLAND_TEMPERATE, 50, 50, 120, false, false, false, 0, WorldTile.Peak.NONE, 0));
		w.sites = List.of(site);
		w.entities = entities;
		w.figures = List.of(figures);
		return new History(w.build());
	}

	private static final HistoricalFigure SMITH_GOD = god(SMITH, "DWARF", "FEMALE", "mountains", "metals", "crafts", "minerals");
	private static final HistoricalFigure REAPER_GOD = god(REAPER, "DWARF", "MALE", "death");
	private static final HistoricalFigure BEAST = god(DRAGON, "DRAGON", "MALE");

	private static int found(Optional<HistoricalFigure> god) {
		return god.map(HistoricalFigure::id).orElse(-1);
	}

	@Test
	void aTempleKnowsItsGodFromWhateverTheExportHas() {
		List<Entity> groups = List.of(group(CIV, "civilization", List.of()), group(ORDER, "religion", List.of(REAPER)));
		Site site = site();
		Gods gods = history(site, groups, SMITH_GOD, REAPER_GOD).gods();
		assertEquals(SMITH, found(gods.of(site, temple(ORDER, SMITH, Fields.EMPTY))));
		assertEquals(REAPER, found(gods.of(site, temple(-1, -1, new Fields(List.of("religion"), List.of("" + ORDER))))));
		assertEquals(REAPER, found(gods.of(site, temple(ORDER, -1, Fields.EMPTY))));
		assertEquals(REAPER, found(gods.of(site, temple(ORDER, 999, Fields.EMPTY))), "a god the export does not have");
		assertEquals(REAPER, found(gods.of(site, temple(-1, -1, Fields.EMPTY))));
	}

	@Test
	void aPlaceFollowsItsPeople() {
		List<Entity> groups = List.of(group(CIV, "civilization", List.of()), group(ORDER, "religion", List.of(REAPER)));
		HistoricalFigure local = person(SITE, 99, worships(SMITH, 30), worships(DRAGON, 80), worships(777, 100));
		assertEquals(DRAGON, found(history(site(), groups, SMITH_GOD, REAPER_GOD, BEAST, local).gods().patron(site())));
		// Someone who lives elsewhere still says what their civilization believes.
		HistoricalFigure stranger = person(-1, CIV, worships(SMITH, 30));
		Gods gods = history(site(), groups, SMITH_GOD, REAPER_GOD, stranger).gods();
		assertEquals(SMITH, found(gods.patron(site())));
		assertEquals(SMITH, found(gods.of(stranger)));
		// Without any believers on record, gods that look like the people will do.
		List<Entity> alone = List.of(group(CIV, "civilization", List.of()));
		assertTrue(history(site(), alone, SMITH_GOD, REAPER_GOD, BEAST).gods().patron(site()).orElseThrow().deity());
		assertEquals(-1, found(history(site(), alone, BEAST).gods().patron(site())));
		assertEquals(-1, found(history(site(), List.of(), SMITH_GOD).gods().patron(site())), "an export without groups");
	}

	@Test
	void titlesAreReadable() {
		assertEquals("goddess of mountains, metals and crafts", Gods.title(SMITH_GOD));
		assertEquals("god of death", Gods.title(REAPER_GOD));
		assertEquals("dragon", Gods.title(BEAST));
	}

	@Test
	void townsWithoutATempleGetAShrine() {
		List<Entity> groups = List.of(group(CIV, "civilization", List.of(SMITH)));
		History history = history(site(), groups, SMITH_GOD);
		TownPlan plan = TownPlan.first(history, new Residents(history), site());
		TownPlan.Plot shrine = plan.plots().getLast();
		assertEquals(TownPlan.Use.TEMPLE, shrine.use());
		assertEquals("Shrine of Name10", shrine.name());
		assertEquals(SMITH, shrine.ownerId());
		// Nobody to pray to.
		History godless = history(site(), groups);
		TownPlan without = TownPlan.first(godless, new Residents(godless), site());
		assertEquals(plan.plots().subList(0, 23), without.plots().subList(0, 23), "the shrine moved other buildings");
		// All 24 cells of this town are taken, so a house nobody owns made way.
		assertEquals(24, plan.plots().size());
		Site hamlet = new Site(SITE, "hamlet", "oakhall", new Coord(0, 0), null, CIV, CIV, List.of(), Fields.EMPTY);
		History small = history(hamlet, groups, SMITH_GOD);
		assertEquals(9, TownPlan.first(small, new Residents(small), hamlet).plots().size());
		// The towns of today have one too, wherever it stands.
		assertEquals(1, TownPlan.of(small, new Residents(small), hamlet).plots().stream().filter(p -> p.name().equals("Shrine of Name10") && p.ownerId() == SMITH).count());
		// A real temple is enough.
		Site holy = site(temple(-1, -1, Fields.EMPTY));
		History devout = history(holy, groups, SMITH_GOD);
		List<TownPlan.Plot> temples = TownPlan.of(devout, new Residents(devout), holy).plots().stream().filter(p -> p.use() == TownPlan.Use.TEMPLE).toList();
		assertEquals(1, temples.size());
		assertEquals("The Hall", temples.getFirst().name());
		assertEquals(SMITH, temples.getFirst().ownerId());
	}

	@Test
	void everyStandingAltarCanBeReached() {
		for (int size : new int[] {9, 13}) {
			TownPlan.Plot plot = new TownPlan.Plot(TownPlan.Use.TEMPLE, "", 0, 0, size, size, 1, SMITH);
			List<Builder.Part> altars = new ArrayList<>();
			Set<List<Integer>> blocked = new HashSet<>();
			int[] altar = Builder.altar(plot);
			Builder.build(plot, SiteFate.Kind.STANDING, 1, (x, y, z, part) -> {
				if (x == altar[0] && y == altar[1] && z == altar[2]) altars.add(part);
				if (y == 1 && x == 0) {
					if (part == Builder.Part.AIR || part == Builder.Part.DOOR) blocked.remove(List.of(x, z));
					else blocked.add(List.of(x, z));
				}
			});
			assertEquals(Builder.Part.ALTAR, altars.getLast());
			for (int z = altar[2] + 1; z <= size / 2; z++) assertTrue(!blocked.contains(List.of(0, z)), "something stands in the way at " + z);
		}
	}

	@Test
	void theSampleWorldHasShrinesOfSeveralGods(@TempDir Path empty) {
		History history = new History(new ExportLibrary(empty).load(ExportLibrary.SAMPLE));
		Residents residents = new Residents(history);
		Set<Integer> worshipped = new HashSet<>();
		for (Site site : history.world().sites()) {
			TownPlan plan = TownPlan.of(history, residents, site);
			for (TownPlan.Plot plot : plan.plots()) {
				if (plot.use() == TownPlan.Use.TEMPLE && plan.fate().kind() == SiteFate.Kind.STANDING) worshipped.add(plot.ownerId());
			}
		}
		assertTrue(!worshipped.contains(-1), "a temple to nobody");
		assertTrue(worshipped.size() >= 3, "only " + worshipped);
	}
}
