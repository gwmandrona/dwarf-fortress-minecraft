package io.github.gwmandrona.dfworlds.living;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.plot.*;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.story.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SchemersTest {
	private static DfWorld sample;

	@BeforeAll
	static void load(@TempDir Path empty) {
		sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
	}

	private static Chronicler world(long seed) { return new Chronicler(sample, List.of(), seed); }

	/** Everyone behind a plot is alive, sane, at home in a town that stands, and in it only once. */
	private static void check(Chronicler chronicler) {
		Present present = chronicler.present();
		Set<Integer> busy = new HashSet<>();
		for (Plot plot : present.plots()) {
			assertTrue(present.figure(plot.villain()).isAlive());
			assertTrue(busy.add(plot.villain()), "In two plots at once");
			for (Agent agent : plot.agents()) {
				assertTrue(present.figure(agent.figure()).isAlive() && busy.add(agent.figure()));
				assertFalse(present.figure(agent.figure()).race().equals("GOBLIN"));
			}
			assertFalse(plot.confession(chronicler.history()).contains("someone forgotten") || plot.confession(chronicler.history()).contains("an unknown people"), plot.confession(chronicler.history()));
			assertFalse(plot.motive(chronicler.history()).contains("someone forgotten"), plot.toString());
		}
		present.captives().forEach((id, captive) -> {
			assertTrue(chronicler.history().homeOf(present.figure(id)).isEmpty(), "A captive can be met at home");
			assertTrue(present.plotOf(captive.villain()).isPresent() || chronicler.trolls().isTroll(present.figure(captive.villain())), "Held by nobody");
		});
	}

	@Test
	void villainsSchemeAndTheWorldTalksAboutIt() {
		Map<String, Integer> seen = new TreeMap<>();
		Set<Plan> plans = new HashSet<>();
		for (long seed = 1; seed <= 6; seed++) {
			Chronicler chronicler = world(seed);
			for (int season = 0; season < 240; season++) {
				List<HistoricalEvent> events = chronicler.pass(Shield.NONE, List.of());
				check(chronicler);
				Teller teller = new Teller(chronicler.history());
				chronicler.present().plots().forEach(p -> plans.add(p.plan()));
				for (HistoricalEvent event : events) {
					Optional<Crime> crime = Crime.of(event);
					crime.ifPresent(c -> seen.merge(c.name(), 1, Integer::sum));
					if (event.type().contains("plot") || event.isType(Events.EXPOSED) || event.isType(Events.FREED) || event.isType(Events.STOLEN) || event.fields().has(Events.TRAITOR)) seen.merge(event.type(), 1, Integer::sum);
					if (crime.isEmpty()) continue;
					String told = teller.tell(event).orElseThrow();
					assertTrue(News.isBig(chronicler.history(), event), told);
					String hand = chronicler.history().figureName(event.fields().getInt(Crime.HAND));
					// Some people share a name.
					boolean namesake = hand.equals(chronicler.history().figureName(History.id(event, "hfid", "target_hfid")));
					assertFalse(!namesake && told.contains(hand), "It says who did it: " + told);
					assertFalse(told.contains(chronicler.history().figureName(event.fields().getInt(Crime.VILLAIN))), "It says who ordered it: " + told);
				}
			}
		}
		System.out.println("Six worlds, 60 years each: " + seen + ", " + plans);
		// Treason takes a war and someone far from their own people. Only one world in eight sees it within 60 years.
		for (long seed = 7; seed <= 100 && plans.size() < Plan.values().length; seed++) {
			Chronicler chronicler = world(seed);
			for (int season = 0; season < 240; season++) {
				chronicler.pass(Shield.NONE, List.of());
				chronicler.present().plots().forEach(p -> plans.add(p.plan()));
			}
		}
		assertEquals(EnumSet.allOf(Plan.class), plans);
		for (Crime crime : Crime.values()) assertTrue(seen.getOrDefault(crime.name(), 0) >= 3, seen.toString());
		assertTrue(seen.getOrDefault(Events.EXPOSED, 0) >= 3 && seen.getOrDefault(Events.FREED, 0) >= 3, seen.toString());
	}

	@Test
	void withoutTheSettingNobodySchemes() {
		Chronicler chronicler = world(2);
		for (int season = 0; season < 200; season++) {
			assertTrue(chronicler.pass(Shield.NONE, List.of(), Strength.USUAL, null).stream().noneMatch(e -> e.type().contains("plot") || Crime.of(e).isPresent()));
		}
	}

	@Test
	void aCrimeNearAPlayerCanBeFollowedToItsEnd() {
		int struck = 0;
		for (int town : List.of(3, 4, 5, 6, 7, 8, 9)) {
			Chronicler chronicler = world(town);
			List<HistoricalEvent> log = new ArrayList<>(chronicler.strike(town, new Shield(Set.of(), Set.of(), Set.of(), Set.of(town)), List.of()));
			HistoricalEvent crime = log.stream().filter(e -> Crime.of(e).isPresent()).findFirst().orElse(null);
			if (crime == null) continue;
			struck++;
			check(chronicler);
			assertFalse(crime.fields().getInt("site_id") == town && (crime.isType(Events.DIED) || crime.isType(Events.ABDUCTED)), "Someone was hurt where a player is");
			Plot plot = chronicler.present().plots().iterator().next();
			Present present = chronicler.present();
			int hand = crime.fields().getInt(Crime.HAND), lieutenant = plot.lieutenant().orElseThrow().figure();
			assertEquals(crime.fields().getInt("site_id"), present.homeOf(hand));
			assertTrue(Ambitions.distance(present.site(present.homeOf(hand)), present.site(town)) <= Schemers.REACH / 2);
			assertEquals(3, Set.of(present.homeOf(hand), present.homeOf(lieutenant), present.homeOf(plot.villain())).size(), "The trail does not lead anywhere");

			log.addAll(chronicler.turnAgent(plot.villain(), hand, true, "Alex", Shield.NONE, List.of()));
			assertTrue(present.plots().iterator().next().hands().isEmpty());
			String convicted = new Teller(chronicler.history()).tell(log.getLast()).orElseThrow();
			assertTrue(convicted.contains("handed to the guards") && convicted.contains("Alex"), convicted);

			boolean alive = town % 2 == 0;
			int site = present.homeOf(plot.villain());
			log.addAll(chronicler.exposeVillain(plot.villain(), site, alive, "Alex", Shield.NONE,
				alive ? List.of() : List.of(new Deed(Deed.Kind.SLEW, plot.villain(), site, 125, "Alex"))));
			assertFalse(present.figure(plot.villain()).isAlive());
			assertTrue(present.plots().isEmpty() && present.captives().isEmpty());
			String ended = new Teller(chronicler.history()).tell(log.stream().filter(e -> e.isType(Events.EXPOSED)).findFirst().orElseThrow()).orElseThrow();
			assertTrue(ended.contains("Alex ended the plot of"), ended);
			System.out.println(ended);
			Chronicler again = new Chronicler(sample, log, town);
			assertEquals(chronicler.history().world().figures().toString(), again.history().world().figures().toString());
		}
		assertTrue(struck >= 6, "Only " + struck + " of 7 towns have a crime near them");
	}

	@Test
	void aVillainWhomAPlayerIsAfterWaits() {
		Chronicler chronicler = world(5);
		chronicler.strike(5, Shield.NONE, List.of());
		Plot plot = chronicler.present().plots().iterator().next();
		Set<Integer> figures = new HashSet<>(Set.of(plot.villain()));
		plot.agents().forEach(a -> figures.add(a.figure()));
		Set<Integer> sites = new HashSet<>();
		figures.forEach(f -> sites.add(chronicler.present().homeOf(f)));
		for (int season = 0; season < 100; season++) {
			chronicler.pass(new Shield(sites, figures, Set.of()), List.of());
			Optional<Plot> now = chronicler.present().plotOf(plot.villain());
			// The world may make it pointless, but it never comes to an end behind the player's back.
			if (now.isEmpty()) return;
			assertEquals(plot, now.get());
		}
	}

	@Test
	void plotsFromTheExportComeFirst() {
		HistoricalFigure schemer = sample.figures().stream().filter(f -> f.isAlive() && f.race().equals("HUMAN") && f.birthYear() + Ages.ADULT < sample.currentYear()
			&& new History(sample).homeOf(f).filter(s -> s.id() == 5).isPresent()).findFirst().orElseThrow();
		HistoricalFigure victim = sample.figures().stream().filter(f -> f.isAlive() && f.race().equals("HUMAN") && f.id() != schemer.id()
			&& new History(sample).homeOf(f).isPresent()).findFirst().orElseThrow();
		Fields fields = schemer.fields().with(Intrigue.FIELD, new Intrigue("assassinate actor", victim.id(), -1, -1, false).toString());
		DfWorld world = withFigure(new HistoricalFigure(schemer.id(), schemer.name(), schemer.race(), schemer.caste(), schemer.sex(), schemer.birthYear(), -1,
			schemer.associatedType(), false, false, schemer.spheres(), schemer.entityLinks(), schemer.siteLinks(), schemer.figureLinks(), schemer.skills(),
			schemer.relationships(), schemer.heldArtifactIds(), fields));
		Chronicler chronicler = new Chronicler(world, List.of(), 1);
		for (int season = 0; season < 80 && chronicler.present().plots().isEmpty(); season++) chronicler.pass(new Shield(Set.of(), Set.of(victim.id()), Set.of()), List.of());
		Plot plot = chronicler.present().plots().iterator().next();
		assertEquals(schemer.id(), plot.villain());
		assertEquals(Plan.REVENGE, plot.plan());
		assertEquals(victim.id(), plot.target());
	}

	/** The sample with one person changed. */
	private static DfWorld withFigure(HistoricalFigure changed) {
		DfWorld.Builder w = new DfWorld.Builder();
		w.name = sample.name();
		w.englishName = sample.englishName();
		w.width = sample.width();
		w.height = sample.height();
		w.currentYear = sample.currentYear();
		w.tiles = sample.tiles();
		w.sites = List.copyOf(sample.sites());
		w.entities = List.copyOf(sample.entities());
		w.figures = sample.figures().stream().map(f -> f.id() == changed.id() ? changed : f).toList();
		w.artifacts = List.copyOf(sample.artifacts());
		w.events = List.copyOf(sample.events());
		w.eventCollections = List.copyOf(sample.eventCollections());
		return w.build();
	}
}
