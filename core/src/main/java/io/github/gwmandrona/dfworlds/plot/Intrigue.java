package io.github.gwmandrona.dfworlds.plot;

import java.util.Locale;

/**
 * A plot that Dwarf Fortress itself recorded for a figure. The game writes each as a nested {@code intrigue_plot}, which the
 * export reader turns into one line, so that it fits among the figure's other fields.
 *
 * @param type   the game's own word, such as "assassinate actor"
 * @param victim the figure it is about, or -1
 */
public record Intrigue(String type, int victim, int artifact, int entity, boolean onHold) {
	/** The field on a figure that holds {@link #toString}. */
	public static final String FIELD = "intrigue_plot";

	public static Intrigue parse(String line) {
		String[] parts = line.split(";", -1);
		if (parts.length != 5) return new Intrigue("", -1, -1, -1, true);
		return new Intrigue(parts[0], number(parts[1]), number(parts[2]), number(parts[3]), Boolean.parseBoolean(parts[4]));
	}

	private static int number(String text) {
		try {
			return Integer.parseInt(text);
		} catch (NumberFormatException e) {
			return -1;
		}
	}

	/** What it comes down to here. Null for those that only gather money or people, which every plot does. */
	public Plan plan() {
		if (artifact >= 0) return Plan.TREASURE;
		String kind = type.toLowerCase(Locale.ROOT).replace('_', ' ');
		if (kind.contains("rank") || kind.contains("government") || kind.contains("infiltrate")) return Plan.USURP;
		return victim >= 0 && kind.endsWith("actor") ? Plan.REVENGE : null;
	}

	@Override
	public String toString() { return type.replace(';', ',') + ";" + victim + ";" + artifact + ";" + entity + ";" + onHold; }
}
