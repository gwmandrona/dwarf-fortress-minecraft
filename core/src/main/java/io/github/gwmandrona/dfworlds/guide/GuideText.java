package io.github.gwmandrona.dfworlds.guide;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads the text files of the guide. What may stand in them is explained in {@code dfworlds/guide/contents.txt}. */
final class GuideText {
	private static final String FOLDER = "/dfworlds/guide/";
	private static final Pattern FIELD = Pattern.compile("([a-z]+):\\s*(.*)");
	private static final Pattern SEAL = Pattern.compile("---\\s*(.*)");
	private static final Pattern COMMAND = Pattern.compile("\\{(recipe|open) ([^}]+)}");

	/** A chapter, or a stage of the walkthrough. */
	record Part(String title, String icon, List<Entry> entries) {
	}

	record Entry(String title, Map<String, String> fields, List<Guide.Section> sections) {
		String field(String name, String otherwise) {
			return fields.getOrDefault(name, otherwise);
		}
	}

	private final List<Part> parts = new ArrayList<>();
	private final Set<String> allowed;
	private final String file;
	private Entry entry;
	/** True until the first line of text below a title. */
	private boolean inFields;
	private final StringBuilder paragraph = new StringBuilder();

	private GuideText(String file, Set<String> allowed) {
		this.file = file;
		this.allowed = allowed;
	}

	static String load(String name) {
		try (InputStream stream = GuideText.class.getResourceAsStream(FOLDER + name + ".txt")) {
			if (stream == null) {
				throw new IllegalArgumentException("The guide has no file " + name + ".txt");
			}
			return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** @param fields the lines like {@code icon: ...} that may stand below a title */
	static List<Part> parse(String file, String text, Set<String> fields) {
		GuideText reader = new GuideText(file, fields);
		int number = 0;
		for (String line : text.lines().toList()) {
			number++;
			try {
				reader.line(line.strip());
			} catch (IllegalArgumentException e) {
				throw new IllegalArgumentException(file + ".txt, line " + number + ": " + e.getMessage(), e);
			}
		}
		reader.endParagraph();
		return reader.parts;
	}

	private void line(String line) {
		if (line.startsWith("#")) {
			return;
		}
		if (line.startsWith("==")) {
			endParagraph();
			if (parts.isEmpty()) {
				throw new IllegalArgumentException("This stands before the first chapter: " + line);
			}
			entry = new Entry(line.substring(2).strip(), new LinkedHashMap<>(), new ArrayList<>());
			entry.sections().add(new Guide.Section(List.of(), "", new ArrayList<>()));
			parts.getLast().entries().add(entry);
			inFields = true;
			return;
		}
		if (line.startsWith("=")) {
			endParagraph();
			String[] halves = halves(line.substring(1), "A chapter needs a title and an item for its picture");
			parts.add(new Part(halves[0], halves[1], new ArrayList<>()));
			entry = null;
			return;
		}
		if (line.isEmpty()) {
			endParagraph();
			return;
		}
		if (entry == null) {
			throw new IllegalArgumentException("This belongs to no page: " + line);
		}
		Matcher field = FIELD.matcher(line);
		if (inFields && field.matches()) {
			if (!allowed.contains(field.group(1))) {
				throw new IllegalArgumentException("There is no field \"" + field.group(1) + "\", only " + allowed);
			}
			if (entry.fields().put(field.group(1), field.group(2).strip()) != null) {
				throw new IllegalArgumentException(field.group(1) + " is there twice");
			}
			return;
		}
		inFields = false;
		Matcher seal = SEAL.matcher(line), command = COMMAND.matcher(line);
		if (seal.matches()) {
			endParagraph();
			if (seal.group(1).isEmpty()) {
				entry.sections().add(new Guide.Section(List.of(), "", new ArrayList<>()));
			} else {
				String[] halves = halves(seal.group(1), "Sealed text needs what opens it, and a line that says so");
				entry.sections().add(new Guide.Section(Mark.list(halves[0]), halves[1], new ArrayList<>()));
			}
		} else if (command.matches()) {
			endParagraph();
			if (command.group(1).equals("recipe")) {
				add(new Guide.Recipe(command.group(2).strip()));
			} else {
				String[] halves = halves(command.group(2), "A button needs what it opens, and what is written on it");
				add(new Guide.Open(halves[0], halves[1]));
			}
		} else if (line.startsWith("|")) {
			endParagraph();
			String[] halves = halves(line.substring(1), "A row needs two halves");
			add(new Guide.Row(halves[0], halves[1]));
		} else {
			if (line.startsWith("- ")) {
				endParagraph();
			}
			paragraph.append(paragraph.isEmpty() ? "" : " ").append(line);
		}
	}

	private static String[] halves(String text, String problem) {
		String[] halves = text.split("\\|", 2);
		if (halves.length != 2 || halves[0].isBlank() || halves[1].isBlank()) {
			throw new IllegalArgumentException(problem + ", with | between them: " + text);
		}
		return new String[] {halves[0].strip(), halves[1].strip()};
	}

	private void endParagraph() {
		if (paragraph.isEmpty()) {
			return;
		}
		String words = paragraph.toString();
		paragraph.setLength(0);
		boolean point = words.startsWith("- ");
		add(new Guide.Text(point ? words.substring(2) : words, point));
	}

	private void add(Guide.Block block) {
		entry.sections().getLast().blocks().add(block);
	}
}
