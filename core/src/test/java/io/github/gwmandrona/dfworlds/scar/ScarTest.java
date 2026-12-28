package io.github.gwmandrona.dfworlds.scar;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The marks that the history of the mod's own world left on the land. */
class ScarTest {
	private static final SurfaceHeight FLAT = (x, z) -> 70;
	private static History history;
	private static List<Scars.Town> towns;
	private static List<Scar> scars;

	@BeforeAll
	static void load(@TempDir Path empty) {
		ExportLibrary library = new ExportLibrary(empty);
		history = new History(library.load(library.defaultName()));
		towns = townsOf(history);
		scars = Scars.exported(history, towns, FLAT, FLAT);
	}

	private static List<Scars.Town> townsOf(History history) {
		WorldScale scale = WorldScale.of(history.world());
		return history.world().sites().stream().map(s -> {
			WorldScale.Area area = scale.areaOf(s);
			return new Scars.Town(s.id(), (area.minX() + area.maxX() + 1) / 2, (area.minZ() + area.maxZ() + 1) / 2, 60);
		}).toList();
	}

	@Test
	void everyBattleOfTheExportHasItsField() {
		Set<Integer> shown = new HashSet<>();
		scars.stream().flatMap(s -> s.battles().stream()).forEach(b -> assertTrue(shown.add(b.id()), b.name() + " twice"));
		long bloody = Battles.exported(history.world()).stream().filter(b -> b.dead() > 0).count();
		assertTrue(bloody > 50 && shown.size() >= bloody * 9 / 10, shown.size() + " of " + bloody);
		assertTrue(scars.stream().anyMatch(s -> s.isBattle() && s.site() < 0), "Nothing in the open");
		assertTrue(scars.stream().anyMatch(s -> !s.isBattle()), "No beasts");
	}

	@Test
	void nothingLiesInATownOrOnSomethingElse() {
		for (int i = 0; i < scars.size(); i++) {
			Scar scar = scars.get(i);
			for (Scars.Town town : towns) {
				for (int dx = -Scar.WIDTH; dx <= Scar.WIDTH; dx += 8) for (int dz = -Scar.LENGTH; dz <= Scar.LENGTH; dz += 10) {
					int x = scar.x() + scar.turnX(dx, dz), z = scar.z() + scar.turnZ(dx, dz);
					assertTrue(scar.contains(x, z));
					assertFalse(Math.max(Math.abs(x - town.x()), Math.abs(z - town.z())) <= town.radius(), scar.id() + " in " + town);
				}
			}
			for (Scar other : scars.subList(0, i)) assertTrue(scar.id() != other.id() && Math.max(Math.abs(scar.x() - other.x()), Math.abs(scar.z() - other.z())) >= 2 * Scar.LENGTH);
		}
	}

	private static List<String> where(List<ScarPlan.Piece> plan) { return plan.stream().map(p -> p.sort() + " " + p.x() + " " + p.z() + " " + p.figures() + " " + p.drawing().size()).toList(); }

	@Test
	void theDeadLieWhereTheyFellAndOnlyOnce() {
		int graves = 0, remains = 0, abused = 0;
		for (Scar scar : scars) {
			List<ScarPlan.Piece> plan = ScarPlan.of(history, scar, 100);
			assertEquals(where(plan), where(ScarPlan.of(history, scar, 100)), "Different each time");
			Set<Integer> here = new HashSet<>();
			Remembrance memory = new Remembrance(history, scars);
			for (ScarPlan.Piece piece : plan) {
				if (piece.who() >= 0) {
					assertTrue(here.add(piece.who()));
					HistoricalFigure dead = history.world().figure(piece.who());
					assertFalse(dead.isAlive(), dead.name());
				}
				if (piece.sort() == ScarPlan.Sort.GRAVE) {
					Battle.Fallen fallen = piece.battle().fallen().stream().filter(f -> f.figure() == piece.who()).findFirst().orElseThrow();
					assertEquals(piece.battle().won(), fallen.attacker(), "The losers were not buried");
					graves++;
				}
				if (piece.sort() == ScarPlan.Sort.REMAINS) remains++;
				if (piece.sort() == ScarPlan.Sort.IMPALED || piece.sort() == ScarPlan.Sort.HANGED) abused++;
				List<String> lines = memory.read(scar, piece);
				assertTrue(lines.size() >= 2, piece.sort() + "");
				lines.forEach(l -> assertFalse(l.isBlank() || l.contains("null") || l.contains("  "), l));
			}
			if (!scar.isBattle()) assertTrue(plan.stream().anyMatch(p -> p.sort() == ScarPlan.Sort.TRACK));
			if (scar.isBattle()) assertEquals(1, plan.stream().filter(p -> p.sort() == ScarPlan.Sort.MONUMENT).count());
		}
		assertTrue(graves > 100 && remains > 100 && abused > 10, graves + " graves, " + remains + " remains, " + abused + " abused");
	}

	@Test
	void theLivingTellOfWhatTheyWentThrough() {
		Remembrance memory = new Remembrance(history, scars);
		int veterans = 0, bereaved = 0, told = 0;
		for (HistoricalFigure person : history.world().figures()) {
			if (!person.isAlive()) continue;
			List<Remembrance.Testimony> all = memory.of(person);
			if (!all.isEmpty()) told++;
			for (Remembrance.Testimony one : all) {
				assertFalse(one.words().contains("null") || one.words().contains("  ") || one.words().contains("-1"), one.words());
				if (one.words().startsWith("I fought")) veterans++;
				if (one.words().contains(" fell in ")) bereaved++;
			}
		}
		assertTrue(veterans > 100 && bereaved > 100, veterans + " veterans, " + bereaved + " bereaved, " + told + " tell something");
	}

	@Test
	void aWorldWithoutWarHasNoFields(@TempDir Path empty) {
		History sample = new History(new ExportLibrary(empty).load(ExportLibrary.SAMPLE));
		for (Scar scar : Scars.exported(sample, townsOf(sample), FLAT, FLAT)) assertFalse(ScarPlan.of(sample, scar, 250).isEmpty());
		SurfaceHeight sea = (x, z) -> 80;
		assertEquals(List.of(), Scars.exported(sample, townsOf(sample), FLAT, sea), "Graves under water");
	}

	@Test
	void whatPlayersBringHomeIsTold() {
		int dead = scars.stream().filter(Scar::isBattle).findFirst().orElseThrow().greatest().fallen().getFirst().figure();
		var event = new io.github.gwmandrona.dfworlds.model.HistoricalEvent(900_000, "bones brought home", null, 100, 0,
			new io.github.gwmandrona.dfworlds.model.Fields(List.of("hfid", "site_id", "player"), List.of("" + dead, "" + towns.getFirst().site(), "Someone")));
		assertTrue(new Teller(history).tell(event).orElseThrow().contains("brought the bones of"));
	}
}
