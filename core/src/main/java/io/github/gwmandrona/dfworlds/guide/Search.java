package io.github.gwmandrona.dfworlds.guide;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/** Finds pages of the guide by a few words, also half-typed or slightly misspelled ones. */
public final class Search {
	/** From this many letters on, one of them may be wrong. */
	private static final int FORGIVING = 5;

	private record Hit(Guide.Page page, int score) {
	}

	private Search() {
	}

	/**
	 * The best first. Every word has to be on the page somewhere.
	 *
	 * @param known  what the reader has come across, or null for everything. Nothing is found in what they may not read yet.
	 * @param naming the name of an item, block or creature by its id
	 */
	public static List<Guide.Page> find(Guide guide, String query, Set<String> known, Function<String, String> naming) {
		List<String> words = words(query);
		if (words.isEmpty()) {
			return List.of();
		}
		List<Guide.Page> exact = find(guide, words, known, naming, false);
		return exact.isEmpty() ? find(guide, words, known, naming, true) : exact;
	}

	private static List<Guide.Page> find(Guide guide, List<String> words, Set<String> known, Function<String, String> naming, boolean forgiving) {
		return guide.pages().map(page -> new Hit(page, score(guide, page, words, known, naming, forgiving))).filter(hit -> hit.score > 0)
			.sorted(Comparator.comparingInt((Hit hit) -> -hit.score)).map(Hit::page).toList();
	}

	private static int score(Guide guide, Guide.Page page, List<String> words, Set<String> known, Function<String, String> naming, boolean forgiving) {
		List<String> title = words(page.title()), extra = words(String.join(" ", page.words()));
		List<String> things = page.about().stream().flatMap(thing -> words(naming.apply(thing)).stream()).toList();
		List<String> chapter = words(guide.chapterOf(page).title()), text = words(page.plain(known));
		int total = 0;
		for (String word : words) {
			int best = Math.max(Math.max(in(title, word, 100, forgiving), in(extra, word, 80, forgiving)),
				Math.max(in(things, word, 60, forgiving), in(chapter, word, 20, forgiving)));
			// A page that keeps coming back to something is more likely about it.
			int often = (int) text.stream().filter(each -> matches(each, word, forgiving)).limit(8).count();
			if (best == 0 && often == 0) {
				return 0;
			}
			total += best + 3 * often;
		}
		return total;
	}

	private static int in(List<String> words, String wanted, int worth, boolean forgiving) {
		int best = 0;
		for (String word : words) {
			if (matches(word, wanted, forgiving)) {
				best = Math.max(best, stem(word).equals(stem(wanted)) ? worth : worth * 2 / 3);
			}
		}
		return best;
	}

	private static boolean matches(String word, String wanted, boolean forgiving) {
		return word.startsWith(stem(wanted)) || forgiving && wanted.length() >= FORGIVING && isClose(word, wanted);
	}

	/** So that "spears" finds a spear. */
	private static String stem(String word) {
		return word.length() > 3 && word.endsWith("s") && !word.endsWith("ss") ? word.substring(0, word.length() - 1) : word;
	}

	/** True if one letter is wrong, missing, too many, or has changed places with the next. */
	static boolean isClose(String a, String b) {
		if (Math.abs(a.length() - b.length()) > 1) {
			return false;
		}
		int start = 0, shorter = Math.min(a.length(), b.length());
		while (start < shorter && a.charAt(start) == b.charAt(start)) {
			start++;
		}
		int end = 0;
		while (end < shorter - start && a.charAt(a.length() - 1 - end) == b.charAt(b.length() - 1 - end)) {
			end++;
		}
		String left = a.substring(start, a.length() - end), right = b.substring(start, b.length() - end);
		return left.length() <= 1 && right.length() <= 1
			|| left.length() == 2 && right.length() == 2 && left.charAt(0) == right.charAt(1) && left.charAt(1) == right.charAt(0);
	}

	static List<String> words(String text) {
		String plain = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replace("'", "");
		return Arrays.stream(plain.split("[^a-z0-9]+")).filter(word -> !word.isEmpty()).toList();
	}
}
