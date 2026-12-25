package io.github.gwmandrona.dfworlds.legend;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.civic.Ballad;
import io.github.gwmandrona.dfworlds.living.*;
import io.github.gwmandrona.dfworlds.market.Ware;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.society.Tie;
import io.github.gwmandrona.dfworlds.society.Ties;
import io.github.gwmandrona.dfworlds.story.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Has somebody do great things in the built-in sample world, and die or retire. */
class LegendTest {
	private static final String HERO = "Zasit Stoutheart";
	private static DfWorld sample;

	@BeforeAll
	static void load(@TempDir Path empty) { sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE); }

	private static List<HistoricalFigure> beasts(Chronicler world) {
		return world.history().world().figures().stream().filter(f -> f.isAlive() && Beasts.isBeast(f)).toList();
	}

	private static Site town(Chronicler world) {
		return world.history().world().sites().stream().filter(s -> world.present().people(s.id()) > 100 && !Outlaws.isCamp(s)
			&& world.history().livingAt(s.id()).size() > 4).findFirst().orElseThrow();
	}

	private static Deed slew(int figure, int site, String who) { return new Deed(Deed.Kind.SLEW, figure, site, 0, who); }

	private static Legend legend(Chronicler world, String name) { return Legend.of(world.history(), world.present().told(), name); }

	private static List<HistoricalEvent> only(Chronicler world, String type) {
		return world.present().told().stream().filter(e -> e.isType(type)).toList();
	}

	@Test
	void whoeverSavesATownIsRememberedThere() {
		Chronicler world = new Chronicler(sample, List.of(), 3);
		Site town = town(world);
		assertEquals("", legend(world, HERO).byname());
		assertEquals("Unknown", legend(world, HERO).standing());
		List<HistoricalEvent> log = new ArrayList<>(world.note(Shield.NONE, beasts(world).stream().limit(2).map(b -> slew(b.id(), town.id(), HERO)).toList()));
		Legend legend = legend(world, HERO);
		assertEquals(2, legend.feats().size());
		assertTrue(legend.renown() >= 14 && legend.infamy() == 0, legend.toString());
		assertTrue(legend.byname().endsWith("slayer"), legend.byname());
		assertTrue(legend.credit().get(town.id()) >= Legend.STATUE);
		for (int i = 0; i < 12; i++) log.addAll(world.pass(Shield.NONE, List.of()));
		List<HistoricalEvent> statues = only(world, Events.STATUE);
		assertEquals(1, statues.size(), "One statue for each town: " + statues);
		String told = new Teller(world.history()).tell(statues.getFirst()).orElseThrow();
		assertTrue(told.contains("put up a statue of " + HERO + ", who slew the "), told);
		assertTrue(News.isBig(world.history(), statues.getFirst()));
		// The same after loading.
		assertEquals(world.present().told(), new Chronicler(sample, log, 3).present().told());
	}

	@Test
	void whoeverFeedsATownIsRememberedThere() {
		Chronicler world = new Chronicler(sample, List.of(), 3);
		Site town = world.history().world().sites().stream().filter(s -> !world.runShort(s.id(), Ware.FOOD, Shield.NONE, List.of()).isEmpty()).findFirst().orElseThrow();
		world.bring(town.id(), 400, HERO, Shield.NONE, List.of());
		Feat feat = legend(world, HERO).feats().getFirst();
		assertEquals(Feat.Kind.HELP, feat.kind());
		assertEquals(town.id(), feat.townId());
		assertTrue(new Teller(world.history()).deedOf(feat.event(), HERO).orElseThrow().startsWith("brought food to "));
	}

	@Test
	void killingTownspeopleMakesNobodyFamousForGood() {
		Chronicler world = new Chronicler(sample, List.of(), 3);
		Site town = town(world);
		List<Deed> murders = world.history().livingAt(town.id()).stream().filter(f -> world.history().killsBy(f.id()).isEmpty()).limit(3).map(f -> slew(f.id(), town.id(), HERO)).toList();
		assertFalse(murders.isEmpty());
		world.pass(Shield.NONE, murders);
		Legend legend = legend(world, HERO);
		assertEquals(0, legend.renown());
		assertTrue(legend.credit().get(town.id()) < 0);
		assertTrue(murders.size() < 2 || legend.byname().equals("the Cruel"), legend.byname());
		assertEquals(List.of(), only(world, Events.STATUE));
	}

	@Test
	void whoeverRetiresLivesOnAmongTheOthers() {
		Chronicler world = new Chronicler(sample, List.of(), 5);
		Site town = town(world);
		List<HistoricalFigure> people = world.history().livingAt(town.id());
		HistoricalFigure friend = people.get(0), foe = people.get(1), victim = people.get(2);
		List<HistoricalEvent> log = new ArrayList<>(world.pass(Shield.NONE, List.of(slew(victim.id(), town.id(), HERO))));
		log.addAll(world.farewell(Farewell.retired(HERO, "HUMAN", town.id(), List.of(friend.id()), List.of(foe.id(), 999_999)), Shield.NONE, List.of()));
		History history = world.history();
		HistoricalFigure hero = Legend.heroNamed(history, HERO).orElseThrow();
		assertTrue(hero.isAlive() && Legend.isHero(hero));
		assertEquals(town.id(), history.homeOf(hero).orElseThrow().id());
		assertTrue(history.world().currentYear() - hero.birthYear() >= Ages.ADULT);
		List<Tie> ties = Ties.of(history, hero, people);
		assertTrue(ties.stream().anyMatch(t -> t.other() == friend.id() && t.kind() == Tie.Kind.FRIEND), ties.toString());
		assertTrue(ties.stream().anyMatch(t -> t.other() == foe.id() && t.kind() == Tie.Kind.GRUDGE), ties.toString());
		assertEquals(1, history.killsBy(hero.id()).size(), "Nobody holds them to account");
		assertTrue(new Teller(history).tell(only(world, Events.RETIRED).getFirst()).orElseThrow().contains(HERO + " laid down their arms and settled in "));
		// Their name still leads to what they did.
		assertEquals(1, legend(world, HERO).feats().size());
		Chronicler again = new Chronicler(sample, log, 5);
		assertEquals(world.present().told().toString(), again.present().told().toString());
		assertEquals(hero.toString(), Legend.heroNamed(again.history(), HERO).orElseThrow().toString());
		for (int i = 0; i < 400; i++) again.pass(Shield.NONE, List.of());
		assertFalse(Legend.heroNamed(again.history(), HERO).orElseThrow().isAlive(), "A hundred years later");
	}

	@Test
	void theDeadAreWrittenDownWithTheirKiller() {
		Chronicler world = new Chronicler(sample, List.of(), 5);
		Site town = town(world);
		HistoricalFigure beast = beasts(world).getFirst();
		world.farewell(new Farewell(HERO, "HUMAN", town.id(), "struck", town.id(), beast.id(), List.of(), List.of()), Shield.NONE, List.of());
		HistoricalFigure hero = Legend.heroNamed(world.history(), HERO).orElseThrow();
		assertFalse(hero.isAlive());
		HistoricalEvent death = only(world, "hf died").getLast();
		assertTrue(world.history().killsBy(beast.id()).contains(death));
		assertTrue(News.isBig(world.history(), death));
		assertTrue(new Teller(world.history()).tell(death).orElseThrow().endsWith(" killed " + HERO + " in " + world.history().siteName(town.id()) + "."));
		world.farewell(new Farewell("Olon", "HUMAN", -1, "fell", -1, -1, List.of(), List.of()), Shield.NONE, List.of());
		assertTrue(new Teller(world.history()).tell(only(world, "hf died").getLast()).orElseThrow().endsWith("Olon fell to their death."));
	}

	@Test
	void battlesNameEveryoneWhoFought() {
		HistoricalEvent battle = new HistoricalEvent(1, Events.BATTLE, "", 100, 0, new Fields(List.of(Events.WITH_DEFENDERS, "site_id"), List.of("Urist and Olon", "-1")));
		assertEquals(Set.of("Urist", "Olon"), Legend.namesIn(List.of(battle)));
		History history = new History(sample);
		assertEquals(Feat.Kind.BATTLE, Legend.of(history, List.of(battle), "Olon").greatest().orElseThrow().kind());
		assertTrue(Legend.of(history, List.of(battle), "Uri").feats().isEmpty());
		assertTrue(new Teller(history).deedOf(battle, "Olon").orElseThrow().startsWith("fought for "));
	}

	@Test
	void singersSingOfThem() {
		Chronicler world = new Chronicler(sample, List.of(), 5);
		Site town = town(world);
		List<HistoricalEvent> before = world.present().told();
		for (long number = 0; number < 12; number++) assertEquals(Ballad.of(world.history(), town, number), Ballad.of(world.history(), before, town, number));
		world.pass(Shield.NONE, List.of(slew(beasts(world).getFirst().id(), town.id(), HERO)));
		Ballad song = Ballad.of(world.history(), world.present().told(), town, 3);
		assertTrue(song.opening().startsWith("sings the song of " + HERO + " the "), song.opening());
		assertTrue(song.verses().getFirst().words().contains(HERO), song.toString());
		assertEquals(Ballad.of(world.history(), town, 4), Ballad.of(world.history(), world.present().told(), town, 4));
	}
}
