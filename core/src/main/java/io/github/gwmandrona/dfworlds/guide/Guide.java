package io.github.gwmandrona.dfworlds.guide;

import io.github.gwmandrona.dfworlds.lore.Pages;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The book that teaches how to play. All of its text is in {@code dfworlds/guide.txt}, which also says how to add to it. */
public record Guide(List<Chapter> chapters) {
	/** The most tabs that fit on the screen. */
	public static final int MOST_CHAPTERS = 10;
	/** Of Minecraft's own book. Nobody would find anything in a longer one. */
	public static final int MOST_PAGES = 140;
	/** The most lines of a chapter's list that fit beside a topic. */
	public static final int MOST_TOPICS = 9;
	private static final Pattern KEY = Pattern.compile("\\{(\\w+)}");
	private static final Guide BOOK = load();

	/** @param icon Minecraft item id without its namespace */
	public record Chapter(String title, String icon, List<Topic> topics) {
	}

	public record Topic(String title, List<Paragraph> paragraphs) {
	}

	/** @param point true for an entry of a list */
	public record Paragraph(String words, boolean point) {
		/** @param keys gives the name of the key for "journal", "legends", "map", "compass" or "hud" */
		public String with(UnaryOperator<String> keys) {
			return KEY.matcher(words).replaceAll(found -> Matcher.quoteReplacement(keys.apply(found.group(1))));
		}
	}

	public static Guide book() {
		return BOOK;
	}

	private static Guide load() {
		try (InputStream stream = Guide.class.getResourceAsStream("/dfworlds/guide.txt")) {
			return parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	static Guide parse(String text) {
		List<Chapter> chapters = new ArrayList<>();
		StringBuilder paragraph = new StringBuilder();
		// The last line is empty, which ends the last paragraph.
		for (String line : (text + "\n\n").lines().map(String::strip).toList()) {
			if (line.startsWith("#")) {
				continue;
			}
			boolean title = line.startsWith("=");
			if (!paragraph.isEmpty() && (title || line.isEmpty() || line.startsWith("- "))) {
				String words = paragraph.toString();
				boolean point = words.startsWith("- ");
				last(last(chapters, words).topics(), words).paragraphs().add(new Paragraph(point ? words.substring(2) : words, point));
				paragraph.setLength(0);
			}
			if (line.startsWith("==")) {
				last(chapters, line).topics().add(new Topic(line.substring(2).strip(), new ArrayList<>()));
			} else if (title) {
				String[] parts = line.substring(1).split("\\|");
				if (parts.length != 2) {
					throw new IllegalArgumentException("A chapter needs a title and an item: " + line);
				}
				chapters.add(new Chapter(parts[0].strip(), parts[1].strip(), new ArrayList<>()));
			} else if (!line.isEmpty()) {
				paragraph.append(paragraph.isEmpty() ? "" : " ").append(line);
			}
		}
		return new Guide(chapters);
	}

	private static <T> T last(List<T> list, String line) {
		if (list.isEmpty()) {
			throw new IllegalArgumentException("This stands before the first chapter or topic: " + line);
		}
		return list.getLast();
	}

	/** The same text for Minecraft's own book, which is what lecterns and players without the mod show. */
	public List<String> pages() {
		Pages pages = new Pages();
		StringBuilder contents = new StringBuilder("What is in here:\n");
		chapters.forEach(chapter -> contents.append("\n- ").append(chapter.title()));
		pages.paragraph(contents.toString()).turn();
		for (Chapter chapter : chapters) {
			for (Topic topic : chapter.topics()) {
				String title = topic.title().toUpperCase(Locale.ROOT);
				// Nobody likes to turn many pages, so topics and chapters share them. A title stays with what follows it.
				if (!pages.hasRoomFor(title, topic.paragraphs().getFirst().with(Guide::usualKey))) {
					pages.turn();
				}
				pages.paragraph(title);
				boolean inList = false;
				for (Paragraph each : topic.paragraphs()) {
					String text = (each.point() ? "- " : "") + each.with(Guide::usualKey);
					if (inList && each.point()) {
						pages.point(text);
					} else {
						pages.flow(text);
					}
					inList = each.point();
				}
			}
		}
		return pages.all();
	}

	private static String usualKey(String name) {
		return switch (name) {
			case "journal" -> "J";
			case "legends" -> "B";
			case "map" -> "M";
			default -> "not set";
		};
	}
}
