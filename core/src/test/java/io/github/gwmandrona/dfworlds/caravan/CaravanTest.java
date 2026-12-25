package io.github.gwmandrona.dfworlds.caravan;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.living.Chronicler;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.News;
import io.github.gwmandrona.dfworlds.living.Shield;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.EventCollection;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Outlaws;
import io.github.gwmandrona.dfworlds.story.QuestMaker;
import io.github.gwmandrona.dfworlds.story.Residents;
import io.github.gwmandrona.dfworlds.story.Rumors;
import io.github.gwmandrona.dfworlds.story.SiteFate;
import io.github.gwmandrona.dfworlds.story.Teller;
import io.github.gwmandrona.dfworlds.travel.Peril;
import io.github.gwmandrona.dfworlds.travel.Route;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CaravanTest {
	private static final DfWorld SAMPLE = new ExportLibrary(Path.of("none")).load(ExportLibrary.SAMPLE);
	private final History history = new History(SAMPLE);
	private final Commerce commerce = new Commerce(history);

	private static Route route(int... xz) {
		List<Road.Point> points = new java.util.ArrayList<>();
		for (int i = 0; i < xz.length; i += 2) points.add(new Road.Point(xz[i], xz[i + 1]));
		return new Road(points).toRoute();
	}

	@Test
	void caravansGoBetweenLivingTownsAtPeace() {
		int trips = 0;
		for (Site site : SAMPLE.sites()) {
			Optional<Commerce.Trip> trip = commerce.from(site.id(), new Random(site.id()));
			if (trip.isEmpty()) continue;
			trips++;
			for (Site end : List.of(trip.get().from(), trip.get().to())) {
				assertEquals(SiteFate.Kind.STANDING, SiteFate.of(history, end).kind());
				assertFalse(Outlaws.isCamp(end));
				assertNotEquals("GOBLIN", commerce.holderOf(end.id()).orElseThrow().race());
			}
			assertNotEquals(trip.get().from().id(), trip.get().to().id());
			assertTrue(commerce.mayTrade(trip.get().from().id(), trip.get().to().id()));
		}
		assertTrue(trips >= 4, trips + " towns send caravans");
	}

	@Test
	void enemiesDoNotTrade() {
		for (EventCollection war : SAMPLE.eventCollections()) {
			if (!war.type().equals("war") || war.endYear() != -1) continue;
			for (Site a : SAMPLE.sites()) {
				for (Site b : SAMPLE.sites()) {
					boolean enemies = commerce.holderOf(a.id()).filter(h -> h.id() == war.aggressorId()).isPresent()
						&& commerce.holderOf(b.id()).filter(h -> h.id() == war.defenderId()).isPresent();
					assertFalse(enemies && commerce.mayTrade(a.id(), b.id()));
				}
			}
		}
	}

	@Test
	void theWayFollowsRoadsAndAvoidsWater() {
		Road road = Road.along(route(0, 0, 1000, 0), (x, z) -> z == 16 ? Road.Land.ROAD : Road.Land.DRY);
		List<Road.Point> between = road.points().subList(1, road.points().size() - 1);
		assertFalse(between.isEmpty());
		assertTrue(between.stream().allMatch(p -> p.z() == 16), between::toString);
		assertEquals(new Road.Point(1000, 0), road.points().getLast());
		Road shore = Road.along(route(0, 0, 1000, 0), (x, z) -> z < 24 ? Road.Land.WET : Road.Land.DRY);
		assertTrue(shore.points().subList(1, shore.points().size() - 1).stream().allMatch(p -> p.z() >= 24));
		assertEquals(road.length(), road.reversed().length(), 0.001);
	}

	@Test
	void progressNeverGoesBack() {
		Road road = new Road(List.of(new Road.Point(0, 0), new Road.Point(100, 0), new Road.Point(100, 100)));
		assertEquals(new Road.Point(100, 50), road.at(150));
		assertEquals(20, road.progress(10, 20, 3), 0.001);
		assertEquals(10, road.progress(10, 2, 0), 0.001);
		assertEquals(new Road.Point(100, 100), road.at(1000));
		assertEquals(new Road.Point(5, 5), new Road(List.of(new Road.Point(5, 5))).at(3));
	}

	@Test
	void guardedCaravansSeeMoreTrouble() {
		Route way = route(0, 0, 1024, 0, 2048, 0);
		List<List<Peril>> quiet = way.stops().stream().map(s -> List.<Peril>of()).toList();
		Random random = new Random(5);
		int alone = 0, guarded = 0;
		for (int i = 0; i < 2000; i++) {
			if (Holdup.roll(history, way, quiet, 0, false, random).isPresent()) alone++;
			Optional<Holdup> holdup = Holdup.roll(history, way, quiet, 1000, true, random);
			if (holdup.isPresent()) {
				guarded++;
				assertTrue(holdup.get().at() > 1000 && holdup.get().at() < 2048, holdup::toString);
				assertEquals(Peril.Kind.BANDITS, holdup.get().kind());
			}
		}
		assertTrue(alone > 150 && alone < 450, "alone " + alone);
		assertTrue(guarded > 450 && guarded < 900, "guarded " + guarded);
	}

	@Test
	void nobodyGetsRichByCarryingGoodsInCircles() {
		for (String seller : List.of("DWARF", "ELF", "HUMAN")) {
			for (String buyer : List.of("DWARF", "ELF", "HUMAN")) {
				for (long seed = 0; seed < 40; seed++) {
					for (Wares.Lot sold : Wares.sold(seller, seed)) {
						for (Wares.Lot wanted : Wares.wanted(buyer, seed)) {
							if (!sold.item().equals(wanted.item())) continue;
							double cost = (double) sold.emeralds() / sold.count(), gain = (double) wanted.emeralds() / wanted.count();
							assertTrue(gain < cost * 0.8, sold + " against " + wanted);
						}
					}
				}
			}
		}
		assertEquals(Wares.sold("DWARF", 7), Wares.sold("DWARF", 7));
		assertEquals(7, Wares.sold("HUMAN", 3).size());
	}

	@Test
	void tradersComeToAPlaceThatAPlayerFounded() {
		Chronicler writer = new Chronicler(SAMPLE, List.of(), 1);
		Site town = SAMPLE.sites().stream().filter(s -> commerce.from(s.id(), new Random(1)).isPresent()).findFirst().orElseThrow();
		var middle = io.github.gwmandrona.dfworlds.geo.WorldScale.of(SAMPLE).areaOf(town);
		writer.found("testhold", commerce.holderOf(town.id()).orElseThrow().id(), middle.minX() + 700, 70, middle.minZ() + 300, "gurt", Shield.NONE, List.of());
		Site fort = writer.history().world().sites().stream().filter(s -> SAMPLE.site(s.id()) == null).findFirst().orElseThrow();
		assertTrue(new Commerce(writer.history()).to(fort.id(), new Random(2)).isPresent());
	}

	@Test
	void whatBecomesOfACaravanIsRemembered() {
		Chronicler writer = new Chronicler(SAMPLE, List.of(), 1);
		Commerce.Trip trip = SAMPLE.sites().stream().flatMap(s -> commerce.from(s.id(), new Random(1)).stream()).findFirst().orElseThrow();
		Site camp = SAMPLE.sites().stream().filter(Outlaws::isCamp).findFirst().orElseThrow();
		HistoricalEvent lost = writer.loseCaravan(trip.from().id(), trip.to().id(), "bandits", camp.ownerId(), camp.id(), "", Shield.NONE, List.of()).getFirst();
		HistoricalEvent vanished = writer.loseCaravan(trip.from().id(), trip.to().id(), "", -1, -1, "", Shield.NONE, List.of()).getFirst();
		HistoricalEvent robbed = writer.loseCaravan(trip.from().id(), trip.to().id(), "", -1, -1, "gurt", Shield.NONE, List.of()).getFirst();
		HistoricalEvent guarded = writer.guardCaravan(trip.from().id(), trip.to().id(), true, "gurt", Shield.NONE, List.of()).getFirst();
		History now = writer.history();
		Teller teller = new Teller(now);
		String from = now.siteName(trip.from().id()), to = now.siteName(trip.to().id());
		assertTrue(teller.tell(lost).orElseThrow().contains(now.entityName(camp.ownerId()) + " robbed a caravan from " + from + " on its way to " + to));
		assertTrue(teller.tell(vanished).orElseThrow().contains("a caravan from " + from + " never arrived in " + to));
		assertTrue(teller.tell(robbed).orElseThrow().contains("gurt robbed a caravan"));
		assertTrue(teller.tell(guarded).orElseThrow().contains("safely to " + to + ", and fought off"));
		assertTrue(News.heardIn(now, writer.present().told(), now.site(trip.to().id()).orElseThrow()).contains(lost));
		Rumors rumors = new Rumors(now, new QuestMaker(now, new Residents(now)), List.of());
		rumors.about(camp.id()).filter(r -> r.kind() == Rumors.Kind.BANDITS)
			.ifPresent(r -> assertTrue(r.words().contains("robbed a caravan from " + from), r.words()));
		// The same after a restart.
		Chronicler again = new Chronicler(SAMPLE, List.of(lost, vanished, robbed, guarded), 1);
		assertTrue(again.present().told().contains(lost));
		assertEquals(Events.CARAVAN_LOST, lost.type());
	}
}
