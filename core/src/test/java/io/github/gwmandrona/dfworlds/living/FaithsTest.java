package io.github.gwmandrona.dfworlds.living;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.archive.*;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.faith.*;
import io.github.gwmandrona.dfworlds.legend.Legend;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.settings.Strength;
import io.github.gwmandrona.dfworlds.story.*;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Prophets, holy wars and cults in the built-in sample world. */
class FaithsTest {
	private static DfWorld sample;

	@BeforeAll
	static void load(@TempDir Path empty) { sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE); }

	private static Chronicler begin(long seed) { return new Chronicler(sample, List.of(), seed); }

	/** The largest town that can be reached by faiths. */
	private static int town(Chronicler c) {
		return c.present().faiths().towns().entrySet().stream().filter(t -> !t.getValue().shares().isEmpty() && c.present().holderOf(c.present().site(t.getKey())) >= 0)
			.max(Comparator.comparingInt(t -> c.present().people(t.getKey()))).orElseThrow().getKey();
	}

	private static HistoricalEvent only(List<HistoricalEvent> events, String type) { return events.stream().filter(e -> e.type().equals(type)).findFirst().orElseThrow(); }

	@Test
	void sharesAlwaysFit() {
		Random dice = new Random(5);
		Following town = new Following(new TreeMap<>(Map.of(3, 60, -5, 20)), 3);
		for (int i = 0; i < 2_000; i++) {
			town = town.with(dice.nextInt(6), dice.nextInt(60) - 25);
			assertTrue(town.shares().values().stream().allMatch(s -> s > 0 && s <= 100), town.toString());
			assertTrue(town.shares().values().stream().mapToInt(s -> s).sum() <= 100, town.toString());
			assertEquals(town, Following.read(town.write()));
		}
	}

	@Test
	void peopleBelieveWhatTheirTownDoes() {
		Following town = new Following(new TreeMap<>(Map.of(1, 70, 2, 20)), 1), later = town.with(2, 10);
		int ones = 0, twos = 0, changed = 0;
		for (int person = 0; person < 4_000; person++) {
			int faith = town.faithOf(person, -1);
			if (faith == 1) ones++;
			if (faith == 2) twos++;
			if (faith != later.faithOf(person, -1)) changed++;
		}
		assertEquals(70, ones / 40.0, 4);
		assertEquals(20, twos / 40.0, 4);
		assertTrue(changed < 700, changed + " changed their mind, where one in ten should");
	}

	@Test
	void faithsRiseSpreadAndFight() {
		Map<String, Integer> all = new TreeMap<>();
		for (long seed = 1; seed <= 4; seed++) {
			Chronicler c = begin(seed);
			List<HistoricalEvent> log = new ArrayList<>();
			for (int season = 0; season < 160; season++) {
				List<HistoricalEvent> events = c.pass(Shield.NONE, List.of());
				log.addAll(events);
				Teller teller = new Teller(c.history());
				for (HistoricalEvent e : events) {
					boolean faith = e.fields().has(Events.CREED) || List.of(Events.MARTYRED, Events.SACRIFICED).contains(History.text(e, "cause"));
					if (!faith || e.type().startsWith(Events.HIDDEN)) continue;
					all.merge(e.type() + " " + History.text(e, "reason"), 1, Integer::sum);
					String told = teller.tell(e).orElseThrow();
					assertFalse(told.contains("unknown") || told.contains("  ") || told.contains("null") || told.contains("forgotten"), told);
				}
				check(c);
			}
			assertEquals(c.present().faiths(), new Chronicler(sample, log, seed).present().faiths(), "A restart changes nothing");
		}
		for (String type : List.of(Events.PROPHET, Events.TURNED, Events.RULER_TURNED, Events.PERSECUTED, Events.CULT_FOUND, Events.DIED, Events.SILENT, Events.FAITH_DIED)) {
			assertTrue(all.keySet().stream().anyMatch(k -> k.startsWith(type)), "Never: " + type + " in " + all);
		}
		assertTrue(all.getOrDefault(Events.WAR + " FAITH", 0) >= 2, "No holy wars: " + all);
	}

	private static void check(Chronicler c) {
		Faiths faiths = c.present().faiths();
		faiths.towns().forEach((site, town) -> {
			assertTrue(c.present().people(site) > 0 || town.shares().isEmpty() || c.present().site(site) != null);
			assertTrue(town.shares().keySet().stream().allMatch(faiths.creeds()::containsKey), "Someone follows a faith that is gone");
			if (faiths.creeds().containsKey(town.temple())) assertFalse(faiths.creeds().get(town.temple()).secret(), "A secret cult has a temple");
		});
		for (Faiths.Prophet prophet : faiths.prophets()) assertTrue(c.present().figure(prophet.figure()).isAlive(), "A dead prophet preaches");
		for (Faiths.Cult cult : faiths.cults()) {
			assertTrue(faiths.creeds().get(cult.creed()).secret());
			assertNull(c.history().world().entity(cult.creed()), "The world knows of a secret cult");
			assertFalse(faiths.known(cult.site()).shares().containsKey(cult.creed()));
			for (HistoricalFigure someone : c.present().residents(cult.site())) assertNotEquals(cult.creed(), c.history().gods().faithOf(someone), "Someone says what they hide");
		}
	}

	@Test
	void nothingHappensIfTurnedOff() {
		Chronicler c = begin(1);
		c.believe(false, null);
		Faiths before = c.present().faiths();
		for (int season = 0; season < 40; season++) {
			for (HistoricalEvent e : c.pass(Shield.NONE, List.of())) assertFalse(e.fields().has(Events.CREED), e.toString());
		}
		assertTrue(c.present().faiths().prophets().isEmpty() && c.present().faiths().cults().isEmpty());
		assertEquals(before.creeds(), c.present().faiths().creeds());
	}

	@Test
	void aPlayerFoundsAFaithAndWinsATown() {
		Chronicler c = begin(1);
		int town = town(c), god = c.present().faiths().creeds().get(c.present().faiths().towns().get(town).largest()).god();
		HistoricalEvent founded = only(c.preach("Urist", Calling.found(god, town, Tenet.BREAD), Shield.NONE, List.of()), Events.FAITH_FOUNDED);
		int creed = founded.fields().getInt(Events.CREED);
		assertEquals(creed, c.present().faiths().of("Urist").orElseThrow().id());
		assertTrue(new Teller(c.history()).tell(founded).orElseThrow().contains("Urist founded the "));
		assertTrue(c.preach("Urist", Calling.found(god, town, Tenet.ROAD), Shield.NONE, List.of()).isEmpty(), "Nobody founds two");
		List<HistoricalEvent> events = new ArrayList<>();
		for (int i = 0; i < 12; i++) events.addAll(c.preach("Urist", Calling.preach(creed, town, 8), Shield.NONE, List.of()));
		assertEquals("Urist", History.text(only(events, Events.TURNED), Events.PLAYER));
		assertEquals(god, c.history().gods().patron(c.history().world().site(town)).orElseThrow().id());
		assertTrue(c.present().residents(town).stream().anyMatch(f -> c.history().gods().faithOf(f) == creed), "Nobody prays as they say");
		Legend legend = Legend.of(c.history(), c.present().told(), "Urist");
		assertEquals("the Prophet", legend.byname());
		assertTrue(about(c, new Ref(Ref.Kind.SITE, town), "Faith").contains(new Ref(Ref.Kind.GROUP, creed)));
		assertTrue(about(c, new Ref(Ref.Kind.GROUP, creed), "Has the temple in").contains(new Ref(Ref.Kind.SITE, town)));
	}

	/** What the legends link to from its page, under this label. */
	private static List<Ref> about(Chronicler c, Ref ref, String label) {
		return new Archive(c.history()).read(ref, 0, false, new Reader(true, Set.of(), Set.of(), List.of())).facts().stream().filter(f -> f.label().equals(label))
			.flatMap(f -> Ref.parse(f.text()).stream()).map(Ref.Span::to).toList();
	}

	@Test
	void aCultIsFoundOut() {
		for (long seed = 1; seed <= 3; seed++) {
			Chronicler c = begin(seed);
			assertFalse(c.stirFaith(town(c), true, Shield.NONE, List.of()).isEmpty());
			Faiths.Cult cult = c.present().faiths().cults().getFirst();
			List<HistoricalEvent> events = c.preach("Urist", Calling.expose(cult.site()), Shield.NONE, List.of());
			String told = new Teller(c.history()).tell(only(events, Events.CULT_FOUND)).orElseThrow();
			assertTrue(told.contains("Urist found out"), told);
			assertFalse(c.present().figure(cult.leader()).isAlive());
			assertTrue(c.present().faiths().cults().isEmpty());
			assertEquals(0, c.present().faiths().towns().get(cult.site()).of(cult.creed()));
		}
	}

	@Test
	void rulersKeepTheirWord() {
		Chronicler c = begin(2);
		int town = town(c);
		c.preach("Urist", Calling.spare(town), Shield.NONE, List.of());
		assertTrue(c.present().faiths().spared().contains(town));
		for (int season = 0; season < 12; season++) {
			assertTrue(c.pass(Shield.NONE, List.of()).stream().noneMatch(e -> e.isType(Events.PERSECUTED) && History.id(e, History.SITE) == town));
		}
		assertFalse(c.present().faiths().spared().contains(town), "Promises do not last forever");
	}

	@Test
	void playersAreNotSurprised() {
		Chronicler c = begin(3);
		for (int season = 0; season < 80; season++) {
			// Villages are founded all the time.
			Set<Integer> all = c.present().sites().stream().map(Site::id).collect(Collectors.toSet());
			for (HistoricalEvent e : c.pass(new Shield(all, Set.of(), Set.of()), List.of(), Strength.USUAL)) {
				assertFalse(e.isType(Events.PERSECUTED) || e.isType(Events.CULT_FOUND) && !History.text(e, "won").equals("true")
					|| List.of(Events.MARTYRED, Events.SACRIFICED).contains(History.text(e, "cause")), "Decided without the player: " + e);
			}
		}
	}
}
