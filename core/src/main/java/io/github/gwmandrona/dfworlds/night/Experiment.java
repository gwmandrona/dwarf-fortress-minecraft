package io.github.gwmandrona.dfworlds.night;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A kind of creature that a necromancer made out of living people and animals.
 *
 * @param race  its id in the export, such as "HFEXP2564 E_BEAST3". The first number is the figure who made it.
 * @param name  what people call one, such as "night's wolf"
 * @param many  the same for more than one
 */
public record Experiment(String race, int maker, Sort sort, String name, String many) {
	/** What came out of it. */
	public enum Sort {
		/** It thinks and speaks. Some of these live among other people. */
		PERSON("HUM"),
		SMALL_FAILURE("FS"), LARGE_FAILURE("FL"), BEAST("BEAST"), GREAT_BEAST("BEASTL");

		private final String code;

		Sort(String code) { this.code = code; }

		public String code() { return code; }
		/** These come alone. */
		public boolean isLarge() { return this == LARGE_FAILURE || this == GREAT_BEAST; }
	}

	private static final Pattern ID = Pattern.compile("HFEXP(\\d+)[ _]E_([A-Z]+)\\d*");

	/** True for the races that necromancers made. */
	public static boolean isRace(String race) { return race.toUpperCase(Locale.ROOT).startsWith("HFEXP"); }

	/** The kind that this race is. Anything the mod does not know counts as a beast. */
	public static Sort sortOf(String race) {
		Matcher id = ID.matcher(race.toUpperCase(Locale.ROOT));
		if (id.matches()) for (Sort sort : Sort.values()) if (sort.code.equals(id.group(2))) return sort;
		return Sort.BEAST;
	}

	/** The figure who made it, or -1. */
	public static int makerOf(String race) {
		Matcher id = ID.matcher(race.toUpperCase(Locale.ROOT));
		return id.matches() ? Integer.parseInt(id.group(1)) : -1;
	}

	/** True for those who can neither speak nor be spoken to. */
	public static boolean isMonster(String race) { return isRace(race) && sortOf(race) != Sort.PERSON; }
}
