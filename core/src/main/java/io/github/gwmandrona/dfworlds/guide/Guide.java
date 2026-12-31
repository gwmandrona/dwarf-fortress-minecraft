package io.github.gwmandrona.dfworlds.guide;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The book that teaches how to play. All of its text is in the folder {@code dfworlds/guide}, a file for each chapter.
 * {@code contents.txt} there names them in order and explains how to write a page.
 */
public record Guide(List<Chapter> chapters) {
	static final Set<String> FIELDS = Set.of("id", "icon", "picture", "about", "words", "opens", "docs", "code", "added");
	/** The keys that a page can name, such as {@code {journal}}. */
	public static final List<String> KEYS = List.of("journal", "legends", "minimap", "compass", "hud", "guide", "move", "moves");
	private static final Pattern KEY = Pattern.compile("\\{(\\w+)}");
	private static final Pattern LINK = Pattern.compile("\\[\\[([a-z0-9-]+)\\|([^\\]]+)]]");
	private static final Guide BOOK = load();

	/** @param icon the id of an item */
	public record Chapter(String title, String icon, List<Page> pages) {
	}

	/**
	 * @param picture the name of a picture in {@code textures/guide}, or an empty string
	 * @param about   ids of the items, blocks and creatures that it explains
	 * @param words   what else people may search for
	 * @param opens   what makes the game point to this page. It can be read before that, too.
	 * @param docs    files in the folder docs that it covers
	 * @param code    packages that it covers
	 * @param added   the day it was written, or an empty string for those from the beginning
	 */
	public record Page(String id, String title, String icon, String picture, String caption, List<String> about, List<String> words,
			List<Mark> opens, List<String> docs, List<String> code, String added, List<Section> sections) {
		/** What the page begins with. Minecraft's own book has only this. */
		public Text lead() {
			return (Text) sections.getFirst().blocks().getFirst();
		}

		/** Everything a reader sees who has come across this much. */
		public String plain(Set<String> known) {
			StringBuilder all = new StringBuilder();
			sections.stream().filter(section -> section.isOpen(known)).flatMap(section -> section.blocks().stream()).forEach(block -> all.append(switch (block) {
				case Text text -> text.words();
				case Row row -> row.name() + " " + row.words();
				case Recipe recipe -> "";
				case Open open -> open.label();
			}).append('\n'));
			return withoutLinks(all.toString());
		}
	}

	/**
	 * A part of a page.
	 *
	 * @param seals what opens it, any one of them, or nothing if everyone can read it
	 * @param hint  what stands there until then
	 */
	public record Section(List<Mark> seals, String hint, List<Block> blocks) {
		/** @param known marks as text, or null for someone who wants to see everything */
		public boolean isOpen(Set<String> known) {
			return seals.isEmpty() || known == null || seals.stream().anyMatch(seal -> known.contains(seal.toString()));
		}
	}

	public sealed interface Block {
	}

	/** @param point true for an entry of a list */
	public record Text(String words, boolean point) implements Block {
	}

	/** One of several things beside what there is to say about it. */
	public record Row(String name, String words) implements Block {
	}

	/** Shows how to make something. */
	public record Recipe(String id) implements Block {
	}

	/** A button that opens another screen, such as {@code journal WORK}. */
	public record Open(String what, String label) implements Block {
	}

	public static Guide book() {
		return BOOK;
	}

	private static Guide load() {
		List<Chapter> chapters = new ArrayList<>();
		for (String line : GuideText.load("contents").lines().map(String::strip).toList()) {
			if (!line.isEmpty() && !line.startsWith("#")) {
				chapters.addAll(parse(line, GuideText.load(line)).chapters());
			}
		}
		return new Guide(List.copyOf(chapters));
	}

	/** @param file only named if there is a mistake in it */
	static Guide parse(String file, String text) {
		return new Guide(GuideText.parse(file, text, FIELDS).stream()
			.map(part -> new Chapter(part.title(), part.icon(), part.entries().stream().map(entry -> page(part, entry)).toList())).toList());
	}

	private static Page page(GuideText.Part part, GuideText.Entry entry) {
		String id = entry.field("id", "");
		if (!id.matches("[a-z0-9-]+")) {
			throw new IllegalArgumentException("The page \"" + entry.title() + "\" needs an id of small letters");
		}
		if (entry.sections().getFirst().blocks().isEmpty() || !(entry.sections().getFirst().blocks().getFirst() instanceof Text)) {
			throw new IllegalArgumentException("The page \"" + entry.title() + "\" has to begin with a sentence that everyone can read");
		}
		String[] picture = entry.field("picture", "").split("\\|", 2);
		return new Page(id, entry.title(), entry.field("icon", part.icon()), picture[0].strip(), picture.length > 1 ? picture[1].strip() : "",
			list(entry.field("about", "")), list(entry.field("words", "")), Mark.list(entry.field("opens", "")), list(entry.field("docs", "")),
			list(entry.field("code", "")), entry.field("added", ""), entry.sections().stream().filter(section -> !section.blocks().isEmpty()).toList());
	}

	private static List<String> list(String text) {
		return Arrays.stream(text.split(",")).map(String::strip).filter(each -> !each.isEmpty()).toList();
	}

	public Stream<Page> pages() {
		return chapters.stream().flatMap(chapter -> chapter.pages().stream());
	}

	public Optional<Page> page(String id) {
		return pages().filter(page -> page.id().equals(id)).findFirst();
	}

	public Chapter chapterOf(Page page) {
		return chapters.stream().filter(chapter -> chapter.pages().contains(page)).findFirst().orElseThrow();
	}

	/** The page that explains this item, block or creature. */
	public Optional<Page> about(String thing) {
		return pages().filter(page -> page.about().contains(thing)).findFirst();
	}

	/** The newest pages, the latest day first. */
	public List<Page> latest(int most) {
		return pages().filter(page -> !page.added().isEmpty()).sorted((a, b) -> b.added().compareTo(a.added())).limit(most).toList();
	}

	/** Everything that opens a page or a part of one. */
	Set<Mark> marks() {
		Set<Mark> marks = new LinkedHashSet<>();
		pages().forEach(page -> {
			marks.addAll(page.opens());
			page.sections().forEach(section -> marks.addAll(section.seals()));
		});
		return marks;
	}

	/** The pages that a player who has just come across this should hear of. */
	public List<Page> openedBy(Collection<String> marks) {
		return pages().filter(page -> Stream.concat(page.opens().stream(), page.sections().stream().flatMap(section -> section.seals().stream()))
			.anyMatch(mark -> marks.contains(mark.toString()))).toList();
	}

	// --- Words -------------------------------------------------------------------------------------------------------

	/** Puts in the names of the keys, for example for "journal". */
	public static String withKeys(String words, UnaryOperator<String> keys) {
		return KEY.matcher(words).replaceAll(found -> Matcher.quoteReplacement(keys.apply(found.group(1))));
	}

	/** @param to the id of a page, or null for ordinary words */
	public record Span(String words, String to) {
	}

	/** Splits words into those that lead to another page and those that do not. */
	public static List<Span> spans(String words) {
		List<Span> spans = new ArrayList<>();
		Matcher link = LINK.matcher(words);
		int end = 0;
		while (link.find()) {
			if (link.start() > end) {
				spans.add(new Span(words.substring(end, link.start()), null));
			}
			spans.add(new Span(link.group(2), link.group(1)));
			end = link.end();
		}
		if (end < words.length()) {
			spans.add(new Span(words.substring(end), null));
		}
		return spans;
	}

	static String withoutLinks(String words) {
		return LINK.matcher(words).replaceAll("$2");
	}

	// --- Other ways to read it ---------------------------------------------------------------------------------------

	/** The first lines of each page for Minecraft's own book, which is what lecterns and players without the mod show. */
	public ShortBook shortBook() {
		return ShortBook.of(this);
	}

	/** What the pages are about, by id, for whoever needs it often. */
	public Map<String, Page> byThing() {
		Map<String, Page> all = new HashMap<>();
		pages().forEach(page -> page.about().forEach(thing -> all.putIfAbsent(thing, page)));
		return all;
	}
}
