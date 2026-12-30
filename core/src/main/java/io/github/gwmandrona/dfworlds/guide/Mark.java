package io.github.gwmandrona.dfworlds.guide;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Something that a player has come across, such as {@code item dfworlds:steel_ingot} or {@code did kept-word}. It opens
 * pages of the {@link Guide} and ticks off steps of the {@link Walkthrough}.
 *
 * @param what an id with its namespace, the name of a {@link io.github.gwmandrona.dfworlds.creature.Role}, or a {@link Milestone}
 */
public record Mark(Kind kind, String what) {
	public enum Kind {
		/** They had one in their pack. */
		ITEM,
		/** They looked at one from close by. */
		BLOCK,
		/** They looked at one from up to 32 blocks away. */
		ENTITY,
		/** The same, for creatures that are somebody in this world. */
		ROLE,
		/** Anything else, see {@link Milestone}. */
		DID
	}

	private static final Pattern ID = Pattern.compile("[a-z0-9_]+:[a-z0-9_/]+");

	public Mark {
		boolean valid = switch (kind) {
			case ITEM, BLOCK, ENTITY -> ID.matcher(what).matches();
			case ROLE -> !what.isEmpty();
			case DID -> Milestone.of(what) != null;
		};
		if (!valid) {
			throw new IllegalArgumentException("There is no " + kind.name().toLowerCase(Locale.ROOT) + " called " + what);
		}
	}

	/** Reads what {@link #toString} writes. */
	public static Mark of(String text) {
		String[] parts = text.strip().split("\\s+");
		if (parts.length != 2) {
			throw new IllegalArgumentException("Write it like \"item minecraft:bread\" or \"did kept-word\", not \"" + text + "\"");
		}
		return new Mark(Kind.valueOf(parts[0].toUpperCase(Locale.ROOT)), parts[1]);
	}

	/** Several, with commas between them. Any one of them is enough. */
	static List<Mark> list(String text) {
		List<Mark> marks = new ArrayList<>();
		for (String each : text.split(",")) {
			if (!each.isBlank()) {
				marks.add(of(each));
			}
		}
		return List.copyOf(marks);
	}

	@Override
	public String toString() {
		return kind.name().toLowerCase(Locale.ROOT) + " " + what;
	}
}
