package io.github.gwmandrona.dfworlds.living;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.archive.Archive;
import io.github.gwmandrona.dfworlds.archive.Leaf;
import io.github.gwmandrona.dfworlds.archive.Reader;
import io.github.gwmandrona.dfworlds.archive.Ref;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.legend.Farewell;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.living.Order.Kind;
import io.github.gwmandrona.dfworlds.living.Reign.Rate;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.Deed;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Players who swear service, hold land and take thrones. */
class ReignTest {
	private static final String HERO = "Zasit";
	private static final int DWARVES = 0, HUMANS = 1, GOBLINS = 3;
	private static DfWorld sample;

	@BeforeAll
	static void load(@TempDir Path empty) { sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE); }

	/** A world, and everything that was written in it. */
	private static final class Tale {
		final List<HistoricalEvent> log = new ArrayList<>();
		final Chronicler writer;

		Tale(long seed) { writer = new Chronicler(sample, List.of(), seed); }

		List<HistoricalEvent> order(Kind kind, int target, String word) { return keep(writer.rule(HERO, new Order(kind, target, word), Shield.NONE, List.of())); }
		List<HistoricalEvent> order(Kind kind, int target) { return order(kind, target, ""); }
		List<HistoricalEvent> season() { return keep(writer.pass(Shield.NONE, List.of())); }

		List<HistoricalEvent> keep(List<HistoricalEvent> events) {
			log.addAll(events);
			Teller teller = new Teller(writer.history());
			for (HistoricalEvent e : events) {
				String words = teller.tell(e).orElse("");
				assertFalse(words.contains("someone forgotten") || words.contains("an unknown") || words.contains("null"), words);
				if (!Events.isHidden(e) && e.fields().has(Events.PLAYER)) assertFalse(words.isEmpty(), "Nobody tells of " + e.type());
			}
			// Whatever happens, the log alone gives the same world.
			assertEquals(List.copyOf(writer.present().reigns()), List.copyOf(new Present(sample, log).reigns()));
			return events;
		}

		Reign reign() { return writer.present().reigns().stream().filter(r -> r.hero().equals(HERO)).findFirst().orElse(null); }
		Estate estate() { return writer.estates().stream().filter(e -> e.reign().hero().equals(HERO)).findFirst().orElseThrow(); }
		Entity people(int civ) { return writer.present().entity(civ); }
		int ruler(int civ) { return people(civ).assignments().getFirst().figureId(); }
		String told(String type) { return new Teller(writer.history()).tell(log.stream().filter(e -> e.isType(type)).reduce((a, b) -> b).orElseThrow()).orElseThrow(); }

		int grant() {
			int town = estate().free().getFirst();
			order(Kind.GRANT, town, Order.FEMININE);
			return town;
		}

		/** Takes the throne with the towns behind them. */
		void rise(int civ) {
			order(Kind.SWEAR, civ);
			grant();
			for (int town : estate().free()) if (estate().backing() < estate().needed()) order(Kind.BACK, town);
			order(Kind.CROWN, civ, Order.FEMININE);
			assertTrue(reign().crowned());
		}
	}

	private static boolean has(List<HistoricalEvent> events, String type) { return events.stream().anyMatch(e -> e.isType(type)); }

	@Test
	void landMakesATitle() {
		Tale tale = new Tale(3);
		tale.order(Kind.SWEAR, HUMANS);
		assertEquals("thane", tale.reign().title(tale.people(HUMANS)));
		List<String> titles = new ArrayList<>();
		for (int i = 0; i < Reign.MOST_FIEFS + 1 && !tale.estate().free().isEmpty(); i++) {
			tale.grant();
			titles.add(tale.reign().title(tale.people(HUMANS)));
		}
		assertEquals(List.of("baroness", "countess", "duchess", "duchess"), titles);
		assertEquals(3, tale.reign().fiefs().size());
		assertTrue(tale.told(Events.LAND_GRANTED).contains("Zasit was given") && tale.told(Events.LAND_GRANTED).contains("became duchess"), tale.told(Events.LAND_GRANTED));
		int town = tale.reign().fiefs().firstKey();
		tale.order(Kind.YIELD, town);
		assertEquals("countess", tale.reign().title(tale.people(HUMANS)));
		tale.order(Kind.SWEAR, DWARVES);
		assertEquals(HUMANS, tale.reign().civ(), "Nobody serves two masters");
		tale.order(Kind.RENOUNCE, -1);
		assertNull(tale.reign());
	}

	@Test
	void taxesPayAndCostLoyalty() {
		Map<Rate, Integer> loyalty = new EnumMap<>(Rate.class), paid = new EnumMap<>(Rate.class);
		for (Rate rate : Rate.values()) {
			Tale tale = new Tale(5);
			tale.writer.trade(false);
			tale.order(Kind.SWEAR, HUMANS);
			int town = tale.grant();
			tale.order(Kind.TAX, town, rate.name());
			List<HistoricalEvent> season = tale.season();
			paid.put(rate, season.stream().filter(e -> e.isType(Events.TAXED)).mapToInt(e -> e.fields().getInt("land")).sum());
			loyalty.put(rate, tale.reign().fiefs().get(town).loyalty());
		}
		for (int i = 1; i < Rate.values().length; i++) {
			Rate less = Rate.values()[i - 1], more = Rate.values()[i];
			assertTrue(paid.get(less) < paid.get(more), paid.toString());
			assertTrue(loyalty.get(less) > loyalty.get(more), loyalty.toString());
		}
		assertEquals(0, paid.get(Rate.NONE));
	}

	@Test
	void aCruelLordIsWarnedAndDrivenOut() {
		for (int seed = 0; seed < 6; seed++) {
			Tale tale = new Tale(seed);
			tale.order(Kind.SWEAR, HUMANS);
			int town = tale.grant();
			tale.order(Kind.TAX, town, Rate.CRUSHING.name());
			int warned = -1, lost = -1;
			for (int i = 0; i < 40 && lost < 0; i++) {
				List<HistoricalEvent> season = tale.season();
				if (warned < 0 && has(season, Events.UNREST)) warned = i;
				if (has(season, Events.LAND_LOST)) lost = i;
				if (tale.reign().fiefs().isEmpty() && lost < 0) break; // War took it first.
			}
			if (lost < 0) continue;
			assertTrue(warned >= 0 && warned < lost, "No warning before the revolt");
			assertTrue(Legend.of(tale.writer.history(), tale.log, HERO).infamy() > 0);
			return;
		}
		fail("Nobody ever rose");
	}

	@Test
	void nobodyRisesWhereThatIsSwitchedOff() {
		Tale tale = new Tale(1);
		tale.writer.unrest(false);
		tale.rise(HUMANS);
		tale.order(Kind.TAX, -1, Rate.CRUSHING.name());
		for (int i = 0; i < 30; i++) {
			List<HistoricalEvent> season = tale.season();
			assertFalse(has(season, Events.UNREST) || has(season, Events.DETHRONED) || has(season, Events.LAND_LOST));
		}
		assertTrue(tale.reign().crowned());
	}

	@Test
	void theTownsMakeAQueen() {
		Tale tale = new Tale(2);
		int before = tale.ruler(HUMANS);
		tale.order(Kind.SWEAR, HUMANS);
		tale.order(Kind.CROWN, HUMANS, Order.FEMININE);
		assertFalse(tale.reign().crowned(), "Nobody asked the towns");
		tale.order(Kind.RENOUNCE, -1);
		tale.rise(HUMANS);
		assertEquals("lady", tale.reign().title(tale.people(HUMANS)));
		assertEquals(-1, tale.ruler(HUMANS));
		assertEquals(before, tale.reign().before());
		assertTrue(tale.writer.ambitions().rulerOf(tale.people(HUMANS)).isEmpty());
		assertTrue(tale.told(Events.CROWNED).contains("step down"), tale.told(Events.CROWNED));
		for (int i = 0; i < 6; i++) {
			tale.season();
			assertEquals(-1, tale.ruler(HUMANS), "Somebody took the throne while she sat on it");
		}
		tale.order(Kind.ABDICATE, -1);
		assertNull(tale.reign());
		assertTrue(tale.ruler(HUMANS) >= 0, "The throne stays empty");
		if (tale.writer.present().figure(before).isAlive()) assertEquals(before, tale.ruler(HUMANS));
	}

	@Test
	void anHeirWaitsForTheThrone() {
		Tale tale = new Tale(2);
		tale.order(Kind.SWEAR, DWARVES);
		tale.grant();
		tale.order(Kind.HEIR, -1);
		assertTrue(tale.reign().heir());
		int ruler = tale.ruler(DWARVES);
		List<HistoricalEvent> events = tale.keep(tale.writer.pass(Shield.NONE, List.of(new Deed(Deed.Kind.SLEW, ruler, 1, 250, "Somebody"))));
		assertTrue(has(events, Events.CROWNED) && tale.reign().crowned());
		assertEquals("queen", tale.reign().title(tale.people(DWARVES)));
		assertTrue(tale.told(Events.CROWNED).contains("promised"));
	}

	@Test
	void goblinsFollowWhoeverSlewTheirRuler() {
		Tale tale = new Tale(2);
		tale.order(Kind.CROWN, GOBLINS, Order.MASCULINE);
		assertNull(tale.reign());
		tale.keep(tale.writer.note(Shield.NONE, List.of(new Deed(Deed.Kind.SLEW, tale.ruler(GOBLINS), 13, 250, HERO))));
		assertEquals(Map.of(GOBLINS, HERO), tale.writer.present().claims());
		// Somebody else sits there already, but not for long.
		tale.order(Kind.RENOUNCE, -1);
		assertTrue(tale.ruler(GOBLINS) >= 0);
		tale.order(Kind.CROWN, GOBLINS, Order.MASCULINE);
		assertTrue(tale.reign().crowned());
		assertTrue(tale.writer.present().claims().isEmpty());
	}

	@Test
	void rulersMakeWarAndPeace() {
		Tale tale = new Tale(4);
		tale.writer.unrest(false);
		tale.rise(HUMANS);
		boolean marched = false, peace = false, refused = false;
		for (int i = 0; i < 60 && !(marched && peace && refused); i++) {
			Estate estate = tale.estate();
			if (estate.foes().isEmpty() && !estate.others().isEmpty()) {
				int enemy = estate.others().getFirst();
				assertTrue(has(tale.order(Kind.WAR, enemy), Events.WAR));
				assertTrue(tale.estate().foes().stream().anyMatch(f -> f.civ() == enemy));
				assertFalse(tale.estate().others().contains(enemy));
			}
			for (Estate.Foe foe : tale.estate().foes()) {
				if (!marched && !foe.targets().isEmpty()) {
					marched = has(tale.order(Kind.MARCH, foe.targets().getFirst()), Events.MARCHED);
					assertTrue(marched && tale.estate().foes().stream().filter(f -> f.civ() == foe.civ()).allMatch(f -> f.marching() && f.targets().isEmpty()));
				} else if (marched) {
					List<HistoricalEvent> answer = tale.order(Kind.PEACE, foe.civ());
					peace |= has(answer, Events.PEACE);
					refused |= has(answer, Events.PEACE_REFUSED);
					if (has(answer, Events.PEACE_REFUSED)) assertTrue(tale.order(Kind.PEACE, foe.civ()).isEmpty(), "They were asked twice");
				}
			}
			List<HistoricalEvent> season = tale.season();
			assertTrue(season.stream().noneMatch(e -> e.isType(Events.MARCHED) && e.fields().getInt("attacker_civ_id") == HUMANS), "An army marched without an order");
			assertTrue(season.stream().noneMatch(e -> e.isType(Events.PEACE) && (e.fields().getInt("source") == HUMANS || e.fields().getInt("destination") == HUMANS)));
		}
		assertTrue(marched && peace && refused, marched + " " + peace + " " + refused);
	}

	@Test
	void giftsReachTheTown() {
		Tale tale = new Tale(4);
		tale.rise(HUMANS);
		int town = tale.estate().towns().stream().filter(t -> !t.own()).findFirst().orElseThrow().site();
		int loyalty = tale.reign().realm().loyalty();
		tale.order(Kind.FEAST, town);
		assertEquals(loyalty + Lords.FEAST_JOY, tale.reign().realm().loyalty());
		assertTrue(tale.order(Kind.FEAST, town).isEmpty(), "Two feasts in one season");
		tale.order(Kind.WALL, town);
		assertTrue(tale.writer.present().isWalled(town));
		assertEquals("It has a wall.", tale.estate().towns().stream().filter(t -> t.site() == town).findFirst().orElseThrow().problems().get(Kind.WALL));
		tale.keep(tale.writer.runShort(town, io.github.gwmandrona.dfworlds.market.Ware.FOOD, Shield.NONE, List.of()));
		assertTrue(tale.writer.present().shortages().containsKey(town));
		tale.order(Kind.RELIEF, town);
		assertFalse(tale.writer.present().shortages().containsKey(town));
		int room = tale.writer.present().roomIn(town);
		for (int i = 0; i < 12 && tale.order(Kind.HOUSES, town).isEmpty(); i++) tale.season();
		assertTrue(tale.writer.present().roomIn(town) > room);
	}

	@Test
	void whoRetiresOnTheThroneKeepsIt() {
		for (boolean died : List.of(false, true)) {
			Tale tale = new Tale(4);
			tale.rise(HUMANS);
			Farewell of = died ? new Farewell(HERO, "HUMAN", 5, "struck", 5, -1, List.of(), List.of()) : Farewell.retired(HERO, "HUMAN", 5, List.of(), List.of());
			List<HistoricalEvent> events = tale.keep(tale.writer.farewell(of, Shield.NONE, List.of()));
			int hero = events.stream().filter(e -> e.isType(Events.FIGURE)).findFirst().orElseThrow().fields().getInt("hfid");
			assertNull(tale.reign());
			assertEquals(!died, tale.ruler(HUMANS) == hero);
			assertTrue(tale.ruler(HUMANS) >= 0);
			tale.season();
		}
	}

	@Test
	void aLongReignKeepsTheWorldWhole() {
		for (int seed = 0; seed < 4; seed++) {
			Tale tale = new Tale(seed);
			tale.rise(HUMANS);
			tale.order(Kind.TAX, -1, Rate.LOW.name());
			for (int i = 0; i < 80 && tale.reign() != null; i++) {
				tale.season();
				if (tale.reign() == null) break;
				for (int civ : tale.reign().offers()) tale.order(Kind.PEACE, civ);
				assertTrue(tale.estate().crownTax() >= 0 && !tale.estate().towns().isEmpty());
			}
			assertNotNull(tale.reign(), "A kind ruler was driven out");
		}
	}

	@Test
	void onlyRealOrdersAreRead() {
		for (Order order : List.of(new Order(Kind.TAX, 12, "LOW"), Order.of(Kind.ABDICATE, -1), new Order(Kind.CROWN, 3, Order.FEMININE))) {
			assertEquals(Optional.of(order), Order.read(order.write()));
		}
		for (String text : List.of("", ":", "tax", "tax:12", "tax:12:FREE", "tax:x:LOW", "feast:-2", "feast:99999999999", "feast:1:now", "Feast:1", "crown:1:feminine:2")) {
			assertEquals(Optional.empty(), Order.read(text), text);
		}
	}

	@Test
	void favorHasToBeEarned() {
		assertFalse(Favor.againstLand(0, 39, 100).isEmpty() || Favor.againstLand(0, 100, 9).isEmpty());
		assertTrue(Favor.againstLand(0, 40, 10).isEmpty());
		assertFalse(Favor.againstLand(1, 40, 10).isEmpty() || Favor.againstLand(Reign.MOST_FIEFS, 100, 100).isEmpty());
		assertTrue(Favor.support(0, 100, 0, true) >= Favor.BACKING, "Respect and a gift are enough");
		assertTrue(Favor.support(0, 60, 1, true) >= Favor.BACKING, "Fine words and a gift are enough");
		assertFalse(Favor.support(0, 80, 0, false) >= Favor.BACKING);
		assertTrue(Favor.support(6, 55, 0, false) >= Favor.BACKING, "They owe the player a lot");
	}

	@Test
	void theLegendsTellOfReigns() {
		Tale tale = new Tale(4);
		tale.rise(HUMANS);
		tale.order(Kind.TAX, -1, Rate.CRUSHING.name());
		tale.order(Kind.WAR, tale.estate().others().getFirst());
		Reader all = new Reader(true, Set.of(), Set.of(), List.of());
		Leaf people = new Archive(tale.writer.history()).read(new Ref(Ref.Kind.GROUP, HUMANS), 0, true, all);
		assertTrue(people.facts().stream().anyMatch(f -> f.label().equals("Ruler") && f.text().equals(HERO)), people.facts().toString());
		for (int i = 0; i < 40 && tale.reign() != null && tale.reign().crowned(); i++) tale.season();
		History plain = tale.writer.history();
		Teller told = new Teller(plain), linked = new Teller(plain.linked());
		Archive archive = new Archive(plain);
		for (HistoricalEvent event : tale.log) {
			String words = linked.tell(event).orElse("");
			assertEquals(told.tell(event).orElse(""), Ref.plain(words));
			if (!event.fields().has(Events.PLAYER) && !event.isType(Events.UNREST) || words.isEmpty()) continue;
			// Each of them can be found on the page of the town or the people that it is about.
			List<Ref> about = Ref.parse(words).stream().map(Ref.Span::to).filter(Objects::nonNull).toList();
			assertFalse(about.isEmpty(), "No link in " + words);
			about.forEach(ref -> assertFalse(archive.read(ref, 0, true, all).moments().isEmpty(), words));
		}
	}
}
