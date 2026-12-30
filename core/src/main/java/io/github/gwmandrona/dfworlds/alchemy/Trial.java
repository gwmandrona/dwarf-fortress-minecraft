package io.github.gwmandrona.dfworlds.alchemy;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Something that somebody tried, and what they saw.
 *
 * @param parts    ids of the items, the first one first
 * @param taught   true if they only read about it
 */
public record Trial(List<String> parts, Form form, Outcome outcome, boolean taught) {
	public boolean isLike(Trial other) { return parts.getFirst().equals(other.parts.getFirst()) && parts.size() == other.parts.size() && parts.containsAll(other.parts); }

	/** For saves and for the client. */
	public String write() {
		return String.join(",", parts) + "|" + form + "|" + outcome.kind() + "|" + outcome.first() + "|" + outcome.second() + "|" + outcome.strength() + "|"
			+ outcome.quenched().stream().map(String::valueOf).collect(Collectors.joining(",")) + "|" + taught;
	}

	/** Empty for what this version cannot read. */
	public static Optional<Trial> read(String text) {
		try {
			String[] parts = text.split("\\|", -1);
			Outcome outcome = new Outcome(Outcome.Kind.valueOf(parts[2]), Integer.parseInt(parts[3]), Integer.parseInt(parts[4]), Integer.parseInt(parts[5]),
				parts[6].isEmpty() ? List.of() : Arrays.stream(parts[6].split(",")).map(Integer::valueOf).toList());
			return Optional.of(new Trial(List.of(parts[0].split(",")), Form.valueOf(parts[1]), outcome, Boolean.parseBoolean(parts[7])));
		} catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
			return Optional.empty();
		}
	}
}
