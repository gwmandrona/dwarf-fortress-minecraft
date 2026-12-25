package io.github.gwmandrona.dfworlds.curse;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.archive.Archive;
import io.github.gwmandrona.dfworlds.archive.Reader;
import io.github.gwmandrona.dfworlds.archive.Ref;
import io.github.gwmandrona.dfworlds.archive.Shelf;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.living.Chronicler;
import io.github.gwmandrona.dfworlds.living.Shield;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.story.Deed;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.QuestMaker;
import io.github.gwmandrona.dfworlds.story.Residents;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CurseTest {
	private static final String SAMPLE = "sample-00125-01-01";

	@TempDir
	Path folder;

	/** The sample world, with more fields on one figure and more sections in DFHack's file. */
	private DfWorld export(int figure, String fields, String sections) throws IOException {
		for (String ending : List.of("-legends.xml", "-legends_plus.xml", "-world_map.csv")) {
			try (InputStream in = ExportLibrary.class.getResourceAsStream("/dfworlds/sample/" + SAMPLE + ending)) {
				String text = new String(in.readAllBytes(), StandardCharsets.ISO_8859_1);
				if (ending.equals("-legends.xml")) {
					int start = text.indexOf("<id>" + figure + "</id>", text.indexOf("<historical_figures>"));
					text = text.substring(0, start) + fields + text.substring(start);
				}
				if (ending.equals("-legends_plus.xml")) text = text.replace("</df_world>", sections + "</df_world>");
				Files.writeString(folder.resolve("region-00125-01-01" + ending), text, StandardCharsets.ISO_8859_1);
			}
		}
		ExportLibrary library = new ExportLibrary(folder);
		return library.load(library.defaultName());
	}

	private DfWorld sample() {
		return new ExportLibrary(folder.resolve("none")).load(ExportLibrary.SAMPLE);
	}

	/** Someone in a town who holds no office. */
	private static HistoricalFigure commoner(DfWorld world) {
		History history = new History(world);
		Residents residents = new Residents(history);
		return world.figures().stream().filter(f -> history.homeOf(f).filter(s -> residents.of(s.id()).contains(f)).isPresent() && !residents.isLeader(f)
			&& f.race().equals("HUMAN")).findFirst().orElseThrow();
	}

	@Test
	void anExportedVampireLivesUnderTheirFalseName() throws IOException {
		DfWorld plain = sample();
		HistoricalFigure person = commoner(plain);
		int home = new History(plain).homeOf(person).orElseThrow().id();
		DfWorld world = export(person.id(), "<active_interaction>DEITY_CURSE_VAMPIRE_1</active_interaction><current_identity_id>7</current_identity_id>",
			"<identities><identity><id>6</id><name>old lie</name><histfig_id>" + person.id() + "</histfig_id><birth_year>3</birth_year></identity>"
			+ "<identity><id>7</id><name>Quiet Baker</name><histfig_id>" + person.id() + "</histfig_id><birth_year>90</birth_year></identity></identities>");
		History history = new History(world);
		HistoricalFigure vampire = world.figure(person.id());
		assertTrue(Curses.isVampire(vampire) && history.homeOf(vampire).isEmpty(), "Everyone knows where the vampire is");
		HistoricalFigure mask = new Residents(history).of(home).stream().filter(Curses::isMask).findFirst().orElseThrow();
		assertEquals("quiet baker", mask.name());
		assertEquals(90, mask.birthYear());
		assertEquals(vampire.id(), Curses.vampireBehind(mask));
		assertFalse(Curses.isVampire(mask));
		assertEquals(new Residents(new History(plain)).of(home).size(), new Residents(history).of(home).size());
		// Nobody is sent after a townsperson who is not really there.
		assertTrue(new QuestMaker(history, new Residents(history)).open(List.of()).stream().noneMatch(q -> q.targetId() == mask.id()));

		// The legends know both, but not that they are one.
		Archive archive = new Archive(history);
		Reader reader = new Reader(true, Set.of(), Set.of(), List.of());
		Ref who = new Ref(Ref.Kind.FIGURE, vampire.id()), alias = new Ref(Ref.Kind.FIGURE, mask.id()), town = new Ref(Ref.Kind.SITE, home);
		assertEquals(1, archive.list(Shelf.PEOPLE, "quiet baker", 0, reader).total());
		assertFalse(archive.read(alias, 0, true, reader).toString().contains(who.mark(history.figureName(vampire.id()))));
		assertTrue(archive.read(who, 0, true, reader).facts().stream().noneMatch(f -> f.text().contains(town.mark(history.siteName(home))) || f.label().equals("Belongs to")));
		assertTrue(archive.read(town, 0, true, reader).facts().stream().noneMatch(f -> f.text().contains(who.code() + '\u0002')));

		Chronicler chronicler = new Chronicler(world, List.of(), 5);
		List<HistoricalEvent> log = new ArrayList<>();
		for (int i = 0; i < 400; i++) log.addAll(chronicler.pass(Shield.NONE, List.of()));
		assertTrue(chronicler.present().toWorld().figure(mask.id()).isAlive(), "The mask died of something");
		assertTrue(chronicler.present().toWorld().figure(vampire.id()).isAlive(), "The vampire died of something");
		assertTrue(log.stream().noneMatch(e -> e.fields().firstIntOf("hfid", "hfid_target", "slayer_hfid", "hist_figure_id") == mask.id()
			&& !e.isType("change hf state")), "The mask made history");
	}

	@Test
	void aVampireWithoutAKnownIdentityMakesOneUp() throws IOException {
		HistoricalFigure person = commoner(sample());
		DfWorld world = export(person.id(), "<active_interaction>DEITY_CURSE_VAMPIRE_1</active_interaction>", "");
		HistoricalFigure mask = world.figures().stream().filter(Curses::isMask).findFirst().orElseThrow();
		assertNotEquals(person.name(), mask.name());
		assertTrue(mask.birthYear() < world.currentYear() - 18);
	}

	@Test
	void aCurseCanBeReadFromItsEvent() throws IOException {
		HistoricalFigure person = commoner(sample());
		DfWorld world = export(person.id(), "", "<historical_events><historical_event><id>99999</id><year>50</year><type>hf_does_interaction</type>"
			+ "<doer_hfid>2</doer_hfid><target_hfid>" + person.id() + "</target_hfid><interaction>DEITY_CURSE_WEREBEAST_2</interaction></historical_event></historical_events>");
		assertEquals(world.events().stream().anyMatch(e -> e.id() == 99999 && e.isType("hf does interaction")), Curses.isWerebeast(world.figure(person.id())));
	}

	@Test
	void strangersComeAndGoAsVampires() {
		DfWorld world = sample();
		History history = new History(world);
		Residents residents = new Residents(history);
		int town = world.sites().stream().map(Site::id).filter(s -> residents.of(s).size() >= 6).findFirst().orElseThrow();
		Chronicler chronicler = new Chronicler(world, List.of(), 1);
		List<HistoricalEvent> log = new ArrayList<>(chronicler.disguise(town, Shield.NONE, List.of()));
		HistoricalFigure mask = new Residents(chronicler.history()).of(town).stream().filter(Curses::isMask).findFirst().orElseThrow();
		HistoricalFigure vampire = chronicler.history().figure(Curses.vampireBehind(mask)).orElseThrow();
		assertTrue(Curses.isVampire(vampire) && chronicler.history().homeOf(vampire).isEmpty());
		assertTrue(world.currentYear() - vampire.birthYear() > 75, "Too young to have a story");
		assertTrue(log.stream().anyMatch(e -> new Teller(chronicler.history()).tell(e).filter(t -> t.contains("to live as a vampire")).isPresent()), "Nobody recorded the curse");

		int victim = residents.of(town).getLast().id();
		log.addAll(chronicler.pass(Shield.NONE, List.of(new Deed(Deed.Kind.DRAINED, victim, town, 125, ""), new Deed(Deed.Kind.FLED, mask.id(), town, 125, ""))));
		Teller teller = new Teller(chronicler.history());
		assertTrue(log.stream().anyMatch(e -> e.isType("hf died") && teller.tell(e).orElse("").contains("drained of blood")));
		assertTrue(log.stream().anyMatch(e -> e.isType("vampire fled") && teller.tell(e).orElse("").contains("the vampire")));
		assertTrue(new Residents(chronicler.history()).of(town).stream().noneMatch(Curses::isMask), "They never left");

		// The same one turns up in the next town, and a saved game remembers all of it.
		List<HistoricalEvent> again = chronicler.disguise(town, Shield.NONE, List.of());
		log.addAll(again);
		HistoricalFigure next = new Residents(chronicler.history()).of(town).stream().filter(Curses::isMask).findFirst().orElseThrow();
		assertNotEquals(mask.id(), next.id());
		assertEquals(vampire.id(), Curses.vampireBehind(next));
		Chronicler loaded = new Chronicler(world, log, 1);
		assertEquals(vampire.id(), Curses.vampireBehind(loaded.history().figure(next.id()).orElseThrow()));

		log = new ArrayList<>(loaded.pass(Shield.NONE, List.of(new Deed(Deed.Kind.UNMASKED, next.id(), town, 125, "gurt"), new Deed(Deed.Kind.SLEW, vampire.id(), town, 125, "gurt"))));
		Teller after = new Teller(loaded.history());
		assertTrue(log.stream().anyMatch(e -> after.tell(e).orElse("").contains("gurt saw through")));
		assertFalse(loaded.history().figure(vampire.id()).orElseThrow().isAlive());
	}

	@Test
	void theTruthCanAlwaysBePiecedTogether() {
		Random random = new Random(1);
		for (int seed = 0; seed < 500; seed++) {
			int size = Casebook.FEWEST + 1 + random.nextInt(18);
			List<Casebook.Witness> town = new ArrayList<>();
			for (int id = 0; id < size; id++) town.add(new Casebook.Witness(id, random.nextInt(5) == 0 ? (id + 1) % size : -1));
			int mask = random.nextInt(size);
			Casebook book = new Casebook(seed, mask, town);
			assertTrue(IntStream.range(0, size).filter(i -> book.of(i).isSign()).count() >= 2, "Too few signs");
			for (int i = 0; i < size; i++) {
				Casebook.Testimony story = book.of(i);
				assertFalse(book.words(i, id -> "P" + id).isBlank() || book.note(i, id -> "P" + id).isBlank());
				assertNotEquals(i, story.about(), "Talks about themselves");
				if (story.isSign()) assertEquals(mask, story.about(), "A sign points at an innocent");
				if (story.kind() == Casebook.Kind.VOUCHES) assertNotEquals(mask, story.about(), "Someone vouches for the vampire");
				// Whoever was seen by mistake has someone who can clear them.
				if (story.kind() == Casebook.Kind.SEEN_OUT && story.about() != mask) {
					assertTrue(IntStream.range(0, size).anyMatch(o -> book.of(o).kind() == Casebook.Kind.VOUCHES && book.of(o).about() == story.about()));
				}
			}
			int accused = book.of(mask).about();
			assertEquals(Casebook.Kind.DENIES_ALIBI, book.of(accused).kind(), "The lie holds");
		}
	}

	@Test
	void theMoonIsFullEveryEighthNight() {
		assertFalse(Moon.isFullNow(14_000), "The first night should be quiet");
		assertTrue(Moon.isFullNow(8 * Moon.DAY + 14_000L));
		assertFalse(Moon.isFullNow(8 * Moon.DAY + 6_000L));
		assertFalse(Moon.isFullNow(9 * Moon.DAY + 14_000L));
		assertEquals(8 * Moon.DAY + Moon.DUSK, Moon.untilFull(0));
		assertEquals(8 * Moon.DAY, Moon.untilFull(8 * Moon.DAY + Moon.DUSK));
	}

	@Test
	void werebeastsKeepTheirKind() {
		DfWorld world = sample();
		HistoricalFigure person = commoner(world);
		WereKind kind = WereKind.of(world, Curses.with(person, Curses.INTERACTION, "DEITY_CURSE_WEREBEAST_1"));
		assertEquals(kind, WereKind.of(world, Curses.with(person, Curses.INTERACTION, "DEITY_CURSE_WEREBEAST_1")));
		assertTrue(WereKind.WEREWOLF.weakness().isMadeInto("golden_sword"));
		assertFalse(WereKind.WEREWOLF.weakness().isMadeInto("iron_sword"));
	}
}
