package io.github.gwmandrona.dfworlds.guide;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.gwmandrona.dfworlds.lore.Pages;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GuideTest {
	@Test
	void readsChaptersTopicsAndLists() {
		Guide guide = Guide.parse("# a note\n= One | book\n== First\nTwo lines\nof text.\n- a\n- b {journal}\n\nEnd.\n== Second\nMore.");
		assertEquals(List.of(new Guide.Chapter("One", "book", List.of(
			new Guide.Topic("First", List.of(new Guide.Paragraph("Two lines of text.", false), new Guide.Paragraph("a", true),
				new Guide.Paragraph("b {journal}", true), new Guide.Paragraph("End.", false))),
			new Guide.Topic("Second", List.of(new Guide.Paragraph("More.", false)))))), guide.chapters());
		assertEquals("b $K", guide.chapters().getFirst().topics().getFirst().paragraphs().get(2).with(key -> "$K"));
		assertThrows(IllegalArgumentException.class, () -> Guide.parse("Lost words"));
		assertThrows(IllegalArgumentException.class, () -> Guide.parse("= No item"));
	}

	@Test
	void theBookIsWellFormed() {
		Guide guide = Guide.book();
		assertTrue(guide.chapters().size() <= Guide.MOST_CHAPTERS, "too many chapters");
		Set<String> titles = new HashSet<>();
		for (Guide.Chapter chapter : guide.chapters()) {
			assertFalse(chapter.topics().isEmpty(), chapter.title() + " is empty");
			assertTrue(chapter.topics().size() <= Guide.MOST_TOPICS, chapter.title() + " has too many topics");
			for (Guide.Topic topic : chapter.topics()) {
				assertTrue(titles.add(topic.title()), topic.title() + " is there twice");
				assertFalse(topic.paragraphs().isEmpty(), topic.title() + " is empty");
				for (Guide.Paragraph paragraph : topic.paragraphs()) {
					paragraph.with(key -> {
						assertTrue(Set.of("journal", "legends", "map", "compass", "hud").contains(key), "unknown key " + key);
						return "";
					});
				}
			}
		}
	}

	@Test
	void fitsIntoMinecraftsOwnBook() {
		List<String> pages = Guide.book().pages();
		assertTrue(pages.size() < Pages.MOST, pages.size() + " pages");
		assertTrue(pages.stream().noneMatch(page -> page.contains("{")), "a key was left out");
		assertTrue(pages.stream().anyMatch(page -> page.contains("Options, Controls")), "the end is missing");
	}
}
