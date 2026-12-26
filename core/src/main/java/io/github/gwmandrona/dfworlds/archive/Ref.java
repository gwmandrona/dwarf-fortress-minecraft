package io.github.gwmandrona.dfworlds.archive;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Something the legends have a page about.
 *
 * <p>Text can carry links: a marked name holds the ref it stands for, in characters that no name has. {@link #parse} takes
 * them apart again.
 */
public record Ref(Kind kind, int id) {
	public enum Kind {
		/** Anyone: people, beasts and gods. */
		FIGURE,
		SITE,
		/** Civilizations, town governments, religions and gangs. */
		GROUP,
		/** An event collection with a name: a war or a battle. */
		WAR,
		ARTIFACT,
		WRITING,
		/** The id counts from the first age. */
		AGE;

		private static final Kind[] ALL = values();
	}

	/** Part of a text. {@code to} is null for words that lead nowhere. */
	public record Span(String words, Ref to) {
	}

	private static final char START = '\u0001', NAME = '\u0002', END = '\u0003';

	/** The same name with a mark that says whose it is. */
	public String mark(String name) {
		return name.isEmpty() ? name : START + code() + NAME + name + END;
	}

	/** Such as "0:123". */
	public String code() { return kind.ordinal() + ":" + id; }

	/** Reads {@link #code}. */
	public static Optional<Ref> of(String code) {
		int colon = code.indexOf(':');
		try {
			return Optional.of(new Ref(Kind.ALL[Integer.parseInt(code.substring(0, colon))], Integer.parseInt(code.substring(colon + 1))));
		} catch (IndexOutOfBoundsException | NumberFormatException e) {
			return Optional.empty();
		}
	}

	public static List<Span> parse(String marked) {
		List<Span> spans = new ArrayList<>();
		int at = 0;
		while (at < marked.length()) {
			int start = marked.indexOf(START, at), name = marked.indexOf(NAME, start + 1), end = marked.indexOf(END, name + 1);
			if (start < 0 || name < 0 || end < 0) break;
			if (start > at) spans.add(new Span(marked.substring(at, start), null));
			spans.add(new Span(marked.substring(name + 1, end), of(marked.substring(start + 1, name)).orElse(null)));
			at = end + 1;
		}
		if (at < marked.length()) spans.add(new Span(marked.substring(at), null));
		return spans;
	}

	/** The text as a reader sees it. */
	public static String plain(String marked) {
		StringBuilder plain = new StringBuilder();
		parse(marked).forEach(span -> plain.append(span.words()));
		return plain.toString();
	}

	/** With a capital at the start, also if that is a marked name. */
	static String capital(String marked) {
		int first = marked.startsWith(String.valueOf(START)) ? marked.indexOf(NAME) + 1 : 0;
		if (first >= marked.length()) return marked;
		int letter = marked.codePointAt(first);
		return marked.substring(0, first) + Character.toString(Character.toUpperCase(letter)) + marked.substring(first + Character.charCount(letter));
	}
}
