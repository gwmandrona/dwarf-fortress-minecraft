package io.github.gwmandrona.dfworlds.season;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** A holiday that a civilization keeps every year, as the export describes it. @param name such as "The Tin Festival" */
public record Occasion(int id, String name, List<Act> acts) {
	/** The field of an entity that holds one of these, as {@link #toString} writes it. */
	public static final String FIELD = "occasion";
	/** The field of an entity that says what a holiday is held for, as the holiday's id and that of an event with | between them. */
	public static final String ORIGIN = "occasion_origin";

	/** @param types what is on the schedule, as the export names it */
	public static Occasion of(int id, String name, List<String> types) {
		return new Occasion(id, name.replace('|', ' ').trim(), types.stream().flatMap(t -> Act.of(t).stream()).distinct().toList());
	}

	static Optional<Occasion> parse(String text) {
		String[] parts = text.split("\\|", -1);
		if (parts.length != 3 || parts[1].isBlank()) return Optional.empty();
		return Optional.of(new Occasion(Integer.parseInt(parts[0]), parts[1],
			parts[2].isEmpty() ? List.of() : Arrays.stream(parts[2].split(",")).map(Act::valueOf).toList()));
	}

	@Override
	public String toString() { return id + "|" + name + "|" + acts.stream().map(Act::name).collect(Collectors.joining(",")); }
}
