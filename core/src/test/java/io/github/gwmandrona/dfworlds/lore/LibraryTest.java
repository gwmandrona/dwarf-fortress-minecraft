package io.github.gwmandrona.dfworlds.lore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.*;
import io.github.gwmandrona.dfworlds.story.*;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LibraryTest {
	private static History history;
	private static Library library;

	@BeforeAll
	static void load(@TempDir Path empty) throws Exception {
		history = new History(new ExportLibrary(empty).load(ExportLibrary.SAMPLE));
		library = new Library(history);
	}

	private static Site libraryTown() {
		return history.world().sites().stream().filter(s -> s.structures().stream().anyMatch(b -> b.type().equals("library"))).findFirst().orElseThrow();
	}

	private static WrittenContent work(String title) {
		return history.world().writtenContents().stream().filter(w -> w.title().equalsIgnoreCase(title)).findFirst().orElseThrow();
	}

	private static String text(Book book) { return String.join("\n", book.pages()).replace('\n', ' '); }

	private static void print(Book book) {
		System.out.println("=== " + book.title() + " | " + book.author() + " | " + book.pages().size() + " pages, " + book.eventIds().size() + " events");
		book.pages().forEach(p -> System.out.println(p + "\n--"));
	}

	@Test
	void readsWhatBooksAreAbout() {
		WrittenContent chronicle = work("The Ashen Years");
		assertEquals(List.of("serious", "mechanical"), chronicle.styles());
		assertEquals("ENTITY", chronicle.references().getFirst().type());
		assertEquals("short story", work("The Night They Came").type());
		assertTrue(work("The Secrets of Life and Death").teachesSecret());
		assertFalse(chronicle.teachesSecret());
		Artifact slab = history.world().artifacts().stream().filter(a -> a.itemType().equals("slab")).findFirst().orElseThrow();
		assertEquals(List.of(work("The Secrets of Life and Death").id()), slab.writingIds());
	}

	@Test
	void booksTellWhatReallyHappened() {
		List<Book> shelves = library.shelves(libraryTown());
		shelves.forEach(LibraryTest::print);
		assertTrue(shelves.size() >= 12, shelves.size() + " books");
		assertEquals(shelves.size(), shelves.stream().map(Book::title).distinct().count());
		Teller teller = new Teller(history);
		for (Book book : shelves) {
			assertFalse(book.teaches());
			assertTrue(!book.eventIds().isEmpty() || book.title().equals("Places That Are No More"), book.title() + " tells of nothing");
			assertTrue(book.eventIds().stream().allMatch(id -> teller.tell(history.world().event(id)).isPresent()));
			assertFalse(text(book).contains("nameless") || text(book).contains("null") || text(book).contains(".."), text(book));
		}
		Book poem = library.scribe().write(work("Flame Over the Hills"));
		assertTrue(poem.eventIds().stream().allMatch(id -> history.world().event(id).year() <= 118), "Nobody writes of what is yet to come");
		assertTrue(poem.author().length() > 3);
	}

	@Test
	void pagesFitTheBook() {
		for (Book book : library.shelves(libraryTown())) {
			assertTrue(book.pages().size() <= 100);
			for (String page : book.pages()) assertTrue(Pages.lines(page) <= 14, Pages.lines(page) + " lines:\n" + page);
		}
		List<String> pages = new Pages().paragraph(String.join(" ", IntStream.range(0, 400).mapToObj(i -> "word" + i).toList())).done();
		assertTrue(pages.size() > 5);
		assertTrue(pages.stream().allMatch(p -> Pages.lines(p) <= 14));
		assertEquals(400, pages.stream().mapToInt(p -> p.split("\\s+").length).sum());
	}

	@Test
	void everyTownAndRuinHasItsStory() {
		int ruins = 0;
		for (Site site : history.world().sites()) {
			if (SiteFate.of(history, site).kind().ruined()) {
				assertFalse(library.remains(site).isEmpty(), site.name());
				ruins++;
			} else {
				assertTrue(library.remains(site).isEmpty());
			}
		}
		assertTrue(ruins > 0);
		assertEquals("Annals of " + Names.within(libraryTown().name()), library.records(libraryTown()).getFirst().title());
	}

	@Test
	void slabsTeachAndNotesHintAtThem() {
		Artifact slab = history.world().artifacts().stream().filter(a -> a.itemType().equals("slab")).findFirst().orElseThrow();
		Artifact codex = history.world().artifacts().stream().filter(a -> a.itemType().equals("book")).findFirst().orElseThrow();
		assertTrue(library.scribe().teaches(slab));
		assertTrue(library.scribe().read(slab).orElseThrow().teaches());
		assertFalse(library.scribe().read(codex).orElseThrow().teaches());
		assertTrue(history.world().artifacts().stream().filter(a -> a.itemType().equals("crown")).allMatch(a -> library.scribe().read(a).isEmpty()));
		Site tower = history.world().sites().stream().filter(s -> s.type().equals("tower") && history.livingAt(s.id()).stream().anyMatch(Scribe::isNecromancer)).findFirst().orElseThrow();
		Book notes = library.scribe().notes(tower).orElseThrow();
		assertFalse(notes.teaches());
		assertTrue(text(notes).contains(Names.within(slab.name())), text(notes));
		print(notes);
		print(library.scribe().read(slab).orElseThrow());
		print(library.scribe().read(codex).orElseThrow());
	}

	@Test
	void aWorldWithoutBooksStillHasRecords() {
		DfWorld.Builder w = new DfWorld.Builder();
		w.width = w.height = 1;
		w.currentYear = 5;
		w.tiles = List.of(new WorldTile(0, 0, Biome.GRASSLAND_TEMPERATE, 50, 50, 120, false, false, false, 0, WorldTile.Peak.NONE, 0));
		Site site = new Site(1, "town", "oakhall", new Coord(0, 0), null, -1, -1, List.of(), Fields.EMPTY);
		w.sites = List.of(site);
		// Nobody knows who wrote this one, or what it is about.
		w.writtenContents = List.of(new WrittenContent(1, "on nothing", "", -1), new WrittenContent(2, "", "poem", 77));
		w.events = List.of(new HistoricalEvent(1, "created site", "", 2, 0, new Fields(List.of("site_id", "civ_id"), List.of("1", "-1"))));
		Library small = new Library(new History(w.build()));
		List<Book> books = small.shelves(site);
		assertEquals(List.of("Annals of Oakhall", "On Nothing"), books.stream().map(Book::title).toList());
		assertTrue(books.stream().allMatch(b -> b.pages().size() > 1));
	}
}
