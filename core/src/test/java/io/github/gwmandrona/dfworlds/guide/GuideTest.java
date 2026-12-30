package io.github.gwmandrona.dfworlds.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class GuideTest {
	private static final String SAMPLE = """
		# a note
		= One | minecraft:book
		== First
		id: first
		icon: minecraft:bell
		picture: town | A town
		about: dfworlds:cage, GUARD
		opens: did talked, item dfworlds:cage
		Two lines
		of [[second|text]].
		- a
		- b {journal}

		| Name | What it is
		{recipe dfworlds:cage}
		{open journal MAP | The map}
		--- did in-cavern | Later.
		Hidden words.
		---
		End.
		== Second
		id: second
		added: 2026-12-30
		More.
		""";

	private static List<String> titles(List<Guide.Page> pages) {
		return pages.stream().map(Guide.Page::title).toList();
	}

	private static List<String> find(String query) {
		return titles(Search.find(Guide.book(), query, Set.of(), id -> id.replaceAll(".*:", "").replace('_', ' ')));
	}

	@Test
	void readsPages() {
		Guide guide = Guide.parse("sample", SAMPLE);
		Guide.Page first = guide.page("first").orElseThrow(), second = guide.page("second").orElseThrow();
		assertEquals("Two lines of [[second|text]].", first.lead().words());
		assertEquals(List.of("minecraft:bell", "town", "A town"), List.of(first.icon(), first.picture(), first.caption()));
		assertEquals("minecraft:book", second.icon(), "without an icon of its own it has that of the chapter");
		assertEquals(List.of(new Guide.Text("a", true), new Guide.Text("b {journal}", true), new Guide.Row("Name", "What it is"),
			new Guide.Recipe("dfworlds:cage"), new Guide.Open("journal MAP", "The map")), first.sections().getFirst().blocks().subList(1, 6));
		assertEquals(3, first.sections().size());
		assertEquals(List.of(second), guide.latest(5));
		assertEquals(first, guide.about("GUARD").orElseThrow());
	}

	@Test
	void sealedTextStaysShutUntilItsTime() {
		Guide guide = Guide.parse("sample", SAMPLE);
		Guide.Page first = guide.page("first").orElseThrow();
		assertFalse(first.plain(Set.of()).contains("Hidden"));
		assertTrue(first.plain(Set.of("did in-cavern")).contains("Hidden"));
		assertTrue(first.plain(null).contains("Hidden"), "for whoever wants to see everything");
		assertEquals(List.of(first), guide.openedBy(List.of("item dfworlds:cage")));
		assertEquals(List.of(first), guide.openedBy(List.of("did in-cavern")));
		assertEquals(List.of(), Search.find(guide, "hidden", Set.of(), id -> id));
		assertEquals(List.of(first), Search.find(guide, "hidden", null, id -> id));
	}

	@Test
	void saysWhereAMistakeIs() {
		for (String wrong : List.of("Lost words", "= No item", "= A | b\n== C\nNo id.", "= A | b\n== C\nid: c\n| Not a sentence | first",
			"= A | b\n== C\nid: c\ncolour: red\nText.", "= A | b\n== C\nid: c\nText.\n--- did nonsense | Later.\nMore.")) {
			assertThrows(IllegalArgumentException.class, () -> Guide.parse("sample", wrong), wrong);
		}
		String message = assertThrows(IllegalArgumentException.class, () -> Guide.parse("sample", "= A | b\nLost words")).getMessage();
		assertTrue(message.contains("sample.txt, line 2"), message);
	}

	@Test
	void splitsLinksAndKeys() {
		assertEquals(List.of(new Guide.Span("See ", null), new Guide.Span("coins", "coins"), new Guide.Span(".", null)), Guide.spans("See [[coins|coins]]."));
		assertEquals("Press <journal>.", Guide.withKeys("Press {journal}.", key -> "<" + key + ">"));
	}

	@Test
	void findsWhatPeopleLookFor() {
		assertEquals("Coins", find("money").getFirst());
		assertEquals("Steel", find("steel").getFirst());
		assertEquals("Steel", find("Steel Pickaxe").getFirst());
		assertEquals("Out in the dark", find("bogeymen").getFirst());
		assertEquals("Trading halls", find("sell").getFirst());
		assertEquals("Gates and bridges", find("drawbrige").getFirst(), "a letter is missing");
		assertEquals("Crime and trial", find("jail").getFirst());
		assertEquals(List.of(), find("xyzzyplugh"));
		assertEquals(List.of(), find("  "));
	}

	@Test
	void fitsIntoMinecraftsOwnBook() {
		List<ShortBook.Leaf> leaves = Guide.book().shortBook().leaves();
		assertTrue(leaves.size() <= 1000, leaves.size() + " leaves");
		assertTrue(leaves.stream().noneMatch(leaf -> leaf.text().contains("{") || leaf.text().contains("[[")), "a key or a link was left in");
		// Each entry of a list leads to where its title stands.
		for (ShortBook.Leaf leaf : leaves) {
			for (ShortBook.Entry entry : leaf.entries()) {
				String there = leaves.get(entry.leaf() - 1).text().replace('\n', ' ');
				assertTrue(there.toLowerCase().startsWith(entry.title().toLowerCase().substring(0, Math.min(8, entry.title().length()))), entry + " leads to " + there);
			}
		}
	}

	@Test
	void theWalkthroughTicksItselfOff() {
		Walkthrough way = Walkthrough.way();
		assertEquals(0, way.current(Set.of()));
		Set<String> firstStage = way.stages().getFirst().steps().stream().map(step -> step.marks().getFirst().toString()).collect(Collectors.toSet());
		assertEquals(1, way.current(firstStage));
		Set<String> all = Walkthrough.watched().stream().map(Mark::toString).collect(Collectors.toSet());
		assertEquals(way.stages().size() - 1, way.current(all), "when everything is done, the last stage stays");
		for (Walkthrough.Stage stage : way.stages()) {
			assertTrue(stage.steps().size() <= Walkthrough.MOST_STEPS, stage.title() + " has too many steps for the journal");
			for (Walkthrough.Step step : stage.steps()) {
				assertTrue(Guide.book().page(step.page()).isPresent(), step.title() + " leads to no page: " + step.page());
				assertTrue(step.how().length() <= 170, step.title() + " is too long for the journal");
				assertFalse(step.how().contains("[[") || step.how().contains("{"), step.title() + " has a link or a key in it");
			}
		}
	}
}
