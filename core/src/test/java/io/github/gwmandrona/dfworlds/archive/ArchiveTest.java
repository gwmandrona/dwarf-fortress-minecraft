package io.github.gwmandrona.dfworlds.archive;

import static org.junit.jupiter.api.Assertions.*;

import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.living.Chronicler;
import io.github.gwmandrona.dfworlds.living.Events;
import io.github.gwmandrona.dfworlds.living.Shield;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.EventCollection;
import io.github.gwmandrona.dfworlds.model.HistoricalEvent;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Beasts;
import io.github.gwmandrona.dfworlds.story.Deed;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Teller;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArchiveTest {
	private static final Reader ALL = new Reader(true, Set.of(), Set.of(), List.of());
	private static DfWorld sample;

	@BeforeAll
	static void load(@TempDir Path empty) {
		sample = new ExportLibrary(empty).load(ExportLibrary.SAMPLE);
	}

	private static List<Listing.Entry> everything(Archive archive, Shelf shelf, Reader reader) {
		List<Listing.Entry> all = new ArrayList<>();
		Listing part;
		do {
			part = archive.list(shelf, "", all.size(), reader);
			all.addAll(part.entries());
		} while (!part.entries().isEmpty());
		assertEquals(part.total(), all.size());
		return all;
	}

	private static List<Leaf.Moment> moments(Archive archive, Ref ref) {
		List<Leaf.Moment> all = new ArrayList<>();
		Leaf part;
		do {
			part = archive.read(ref, all.size(), true, ALL);
			all.addAll(part.moments());
		} while (!part.moments().isEmpty());
		assertEquals(part.total(), all.size());
		return all;
	}

	@Test
	void namesBecomeLinksAndWordsAgain() {
		Ref ref = new Ref(Ref.Kind.FIGURE, 12);
		String text = "In Home, " + ref.mark("Amûk") + " slept.";
		assertEquals(List.of(new Ref.Span("In Home, ", null), new Ref.Span("Amûk", ref), new Ref.Span(" slept.", null)), Ref.parse(text));
		assertEquals("In Home, Amûk slept.", Ref.plain(text));
		assertEquals("The Hall", Ref.plain(Ref.capital(ref.mark("the Hall"))));
		assertEquals(ref, Ref.of(ref.code()).orElseThrow());
		for (String broken : List.of("", "1", "99:1", "a:b", "1:")) assertTrue(Ref.of(broken).isEmpty(), broken);
	}

	@Test
	void linkedHistoryReadsLikeThePlainOne() {
		History plain = new History(sample);
		Teller told = new Teller(plain), linked = new Teller(plain.linked());
		for (HistoricalEvent event : sample.events()) {
			assertEquals(told.tell(event), linked.tell(event).map(Ref::plain));
		}
	}

	@Test
	void everythingHasAPageAndEveryLinkLeadsSomewhere() {
		Chronicler chronicler = new Chronicler(sample, List.of(), 3);
		for (int season = 0; season < 160; season++) chronicler.pass(Shield.NONE, List.of());
		History history = chronicler.history();
		Archive archive = new Archive(history);
		int links = 0;
		for (Shelf shelf : Shelf.values()) {
			List<Listing.Entry> entries = everything(archive, shelf, ALL);
			assertFalse(entries.isEmpty(), "Nothing under " + shelf);
			for (Listing.Entry entry : entries) {
				Leaf leaf = archive.read(entry.ref(), 0, true, ALL);
				assertEquals(entry.name(), leaf.name());
				assertFalse(entry.detail().isBlank() || leaf.about().isBlank(), leaf.toString());
				List<String> texts = new ArrayList<>(List.of(leaf.about()));
				leaf.facts().forEach(f -> texts.add(f.text()));
				leaf.moments().forEach(m -> texts.add(m.text()));
				for (String text : texts) {
					assertFalse(text.contains("null") || Ref.plain(text).chars().anyMatch(c -> c < ' '), text);
					for (Ref.Span span : Ref.parse(text)) {
						if (span.to() == null) continue;
						links++;
						assertFalse(archive.read(span.to(), 0, false, ALL).name().isEmpty(), "Nothing behind " + span);
					}
				}
			}
		}
		assertTrue(links > 1000, links + " links");
		// What happened after the export is in there, also on the pages of the wars it was part of.
		HistoricalEvent birth = history.world().events().stream().filter(e -> sample.event(e.id()) == null && e.isType(Events.GREW_UP)).findFirst().orElseThrow();
		assertTrue(moments(archive, new Ref(Ref.Kind.FIGURE, birth.fields().getInt("hfid"))).stream().anyMatch(m -> m.year() == birth.year() && Ref.plain(m.text()).contains("came of age")));
		EventCollection war = history.world().eventCollections().stream().filter(c -> sample.eventCollection(c.id()) == null && c.type().equals("war"))
			.filter(c -> history.world().events().stream().anyMatch(e -> e.isType(Events.ATTACKED) && History.id(e, "attacker_civ_id") == c.aggressorId()
				&& History.id(e, "defender_civ_id") == c.defenderId() && e.year() > c.startYear() && (c.endYear() < 0 || e.year() < c.endYear()))).findFirst().orElseThrow();
		assertTrue(moments(archive, new Ref(Ref.Kind.WAR, war.id())).stream().anyMatch(m -> Ref.plain(m.text()).contains(" attacked ")));
	}

	@Test
	void searchTakesAnyWordsAndIgnoresAccents() {
		Archive archive = new Archive(new History(sample));
		HistoricalFigure dragon = sample.figures().stream().filter(f -> f.race().equals("DRAGON")).findFirst().orElseThrow();
		assertTrue(archive.list(Shelf.BEASTS, "DRAGON", 0, ALL).entries().stream().anyMatch(e -> e.ref().id() == dragon.id()));
		assertEquals(0, archive.list(Shelf.PEOPLE, "no such name", 0, ALL).total());
		HistoricalFigure accented = sample.figures().stream().filter(f -> !Beasts.isBeast(f) && !f.deity() && f.name().chars().anyMatch(c -> c > 127)).findFirst().orElseThrow();
		String typed = java.text.Normalizer.normalize(accented.name(), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
		assertEquals(accented.id(), archive.list(Shelf.PEOPLE, typed, 0, ALL).entries().getFirst().ref().id());
		assertEquals(0, archive.list(Shelf.PEOPLE, "", 1_000_000, ALL).entries().size());
		assertTrue(archive.list(Shelf.PEOPLE, "", -5, ALL).entries().size() > 1);
	}

	@Test
	void someoneWhoKnowsLittleReadsLittle() {
		Archive archive = new Archive(new History(sample));
		Teller teller = new Teller(new History(sample));
		Reader stranger = archive.reader(Set.of(), List.of(), List.of());
		for (Shelf shelf : Shelf.values()) {
			assertEquals(shelf == Shelf.AGES ? sample.eras().size() : 0, archive.list(shelf, "", 0, stranger).total(), shelf.name());
		}
		assertEquals(0, archive.read(new Ref(Ref.Kind.AGE, 0), 0, true, stranger).total());

		HistoricalEvent kill = sample.events().stream().filter(e -> e.isType("hf died") && History.id(e, "slayer_hfid", "slayer_hf") >= 0 && teller.tell(e).isPresent()).findFirst().orElseThrow();
		Ref slayer = new Ref(Ref.Kind.FIGURE, History.id(kill, "slayer_hfid", "slayer_hf")), victim = new Ref(Ref.Kind.FIGURE, History.id(kill, "hfid", "victim_hf"));
		assertEquals("", archive.read(slayer, 0, true, stranger).name());
		Reader reader = archive.reader(Set.of(), List.of(kill.id()), List.of());
		Leaf leaf = archive.read(slayer, 0, true, reader);
		assertEquals(1, leaf.total());
		assertEquals("", archive.read(new Ref(Ref.Kind.FIGURE, sample.figures().stream().map(HistoricalFigure::id)
			.filter(id -> !reader.known().contains(new Ref(Ref.Kind.FIGURE, id))).findFirst().orElseThrow()), 0, true, reader).name());
		assertTrue(leaf.facts().stream().flatMap(f -> Ref.parse(f.text()).stream()).allMatch(s -> s.to() == null || reader.known().contains(s.to())), leaf.toString());
		assertFalse(archive.read(victim, 0, true, reader).name().isEmpty());
	}

	@Test
	void deedsCountBeforeHistoryHasThem() {
		Archive archive = new Archive(new History(sample));
		HistoricalFigure dragon = sample.figures().stream().filter(f -> f.race().equals("DRAGON") && f.isAlive()).findFirst().orElseThrow();
		Reader reader = new Reader(true, Set.of(), Set.of(), List.of(new Deed(Deed.Kind.SLEW, dragon.id(), 6, sample.currentYear(), "Rimtar")));
		Leaf leaf = archive.read(new Ref(Ref.Kind.FIGURE, dragon.id()), 0, true, reader);
		assertTrue(leaf.about().endsWith("Dead."), leaf.about());
		assertTrue(Ref.plain(leaf.moments().getLast().text()).startsWith("Rimtar slew "), leaf.moments().toString());
		assertTrue(leaf.facts().stream().noneMatch(f -> f.label().equals("Lair")));
		assertTrue(archive.list(Shelf.BEASTS, "", 0, reader).entries().stream().anyMatch(e -> e.ref().id() == dragon.id() && e.detail().endsWith(", dead")));
	}
}
