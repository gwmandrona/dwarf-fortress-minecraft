package io.github.gwmandrona.dfworlds.guide;

import io.github.gwmandrona.dfworlds.lore.Pages;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The guide as Minecraft's own book: the first lines of each page, and lists of chapters and pages to click on.
 *
 * @param leaves the pages of the book
 */
public record ShortBook(List<Leaf> leaves) {
	/** As many lines of a list as fit on a leaf below its title. */
	private static final int LISTED = 11;

	/** A leaf is either text or a list with a title. */
	public record Leaf(String text, List<Entry> entries) {
	}

	/** @param leaf where a click leads, counted from 1 as Minecraft does */
	public record Entry(String title, int leaf) {
	}

	static ShortBook of(Guide guide) {
		// Where things are is only known once everything has its place, and the lists come first.
		List<List<List<String>>> texts = new ArrayList<>();
		for (Guide.Chapter chapter : guide.chapters()) {
			texts.add(chapter.pages().stream().map(ShortBook::text).toList());
		}
		int next = 1 + lists(guide.chapters().size());
		List<Entry> chapters = new ArrayList<>();
		List<Leaf> rest = new ArrayList<>();
		for (int i = 0; i < guide.chapters().size(); i++) {
			Guide.Chapter chapter = guide.chapters().get(i);
			chapters.add(new Entry(chapter.title(), next));
			next += lists(chapter.pages().size());
			List<Entry> pages = new ArrayList<>();
			for (int j = 0; j < chapter.pages().size(); j++) {
				pages.add(new Entry(chapter.pages().get(j).title(), next));
				next += texts.get(i).get(j).size();
			}
			rest.addAll(list(chapter.title(), pages));
			texts.get(i).forEach(text -> text.forEach(leaf -> rest.add(new Leaf(leaf, List.of()))));
		}
		List<Leaf> all = new ArrayList<>(list("What is in here", chapters));
		all.addAll(rest);
		return new ShortBook(List.copyOf(all));
	}

	private static List<String> text(Guide.Page page) {
		return new Pages().paragraph(page.title().toUpperCase(Locale.ROOT))
			.flow(Guide.withKeys(Guide.withoutLinks(page.lead().words()), ShortBook::usualKey)).all();
	}

	private static int lists(int entries) {
		return (entries + LISTED - 1) / LISTED;
	}

	private static List<Leaf> list(String title, List<Entry> entries) {
		List<Leaf> leaves = new ArrayList<>();
		for (int from = 0; from < entries.size(); from += LISTED) {
			leaves.add(new Leaf(title, List.copyOf(entries.subList(from, Math.min(entries.size(), from + LISTED)))));
		}
		return leaves;
	}

	private static String usualKey(String name) {
		return switch (name) {
			case "journal" -> "J";
			case "legends" -> "B";
			case "minimap" -> "M";
			case "hud" -> "H";
			case "guide" -> "K";
			default -> "(not set)";
		};
	}
}
