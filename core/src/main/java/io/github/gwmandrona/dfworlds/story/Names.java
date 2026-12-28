package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Turns the export's raw spellings into readable text. */
public final class Names {
	private static final Set<String> SMALL = Set.of("the", "of", "and", "in", "to", "a", "an", "for", "with");

	private Names() {}

	/** Names are exported in lower case: "urist hammerfell the bold" becomes "Urist Hammerfell the Bold". */
	public static String title(String raw) {
		if (raw == null || raw.isBlank()) return "";
		StringBuilder out = new StringBuilder();
		for (String word : raw.trim().split("\\s+")) {
			if (!out.isEmpty()) out.append(' ');
			if (!out.isEmpty() && SMALL.contains(word)) out.append(word);
			else out.appendCodePoint(Character.toUpperCase(word.codePointAt(0)))
					.append(word.substring(Character.charCount(word.codePointAt(0))));
		}
		return out.toString();
	}

	/** A name for the middle of a sentence: "the Hall of Dawn", not "The Hall of Dawn". */
	public static String within(String raw) {
		String title = title(raw);
		return title.startsWith("The ") ? "the " + title.substring(4) : title;
	}

	/** Capitalizes the start of every sentence in the text. */
	public static String sentences(String text) {
		return java.util.regex.Pattern.compile("(^|[.?!] )(\\p{Ll})").matcher(text)
			.replaceAll(m -> m.group(1) + m.group(2).toUpperCase(Locale.ROOT));
	}

	/** What the figure is. DFHack exports the name of its race, which the id often does not tell, such as "gloom troll" for NIGHT_CREATURE_1. */
	public static String race(HistoricalFigure figure) {
		List<String> known = figure.fields().all("race");
		return known.size() > 1 && !known.getLast().isBlank() ? known.getLast().toLowerCase(Locale.ROOT).replace('_', ' ') : race(figure.race());
	}

	/** "FORGOTTEN_BEAST_12" becomes "forgotten beast". */
	public static String race(String raw) {
		if (raw == null || raw.isBlank()) return "creature";
		String race = raw.toLowerCase(Locale.ROOT).replaceAll("[_ ]\\d+$", "").replace('_', ' ').trim();
		// The game's ids for these two are not their names.
		return switch (race) {
			case "colossus bronze" -> "bronze colossus";
			case "bird roc" -> "roc";
			default -> race.startsWith("hfexp") ? "experiment" : race;
		};
	}

	/** What a whole people is called: "DWARF" becomes "dwarves". */
	public static String people(String raw) {
		String race = race(raw);
		return switch (race) {
			case "dwarf" -> "dwarves";
			case "elf" -> "elves";
			default -> race + "s";
		};
	}

	public static String withArticle(String noun) {
		return (!noun.isEmpty() && "aeiou".indexOf(noun.charAt(0)) >= 0 ? "an " : "a ") + noun;
	}
}
