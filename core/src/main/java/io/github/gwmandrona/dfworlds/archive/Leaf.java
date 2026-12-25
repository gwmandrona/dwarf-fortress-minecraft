package io.github.gwmandrona.dfworlds.archive;

import java.util.List;

/**
 * What the legends tell about one thing. All texts but the name can hold links, see {@link Ref}.
 *
 * @param name    empty if there is nothing the reader may know
 * @param about   a sentence or two
 * @param great   true if only the {@code total} events that mattered are listed, out of {@code all}
 * @param offset  how many of the listed events come before the first of these
 * @param moments part of its events, oldest first
 */
public record Leaf(Ref ref, String name, String about, List<Fact> facts, boolean great, int all, int total, int offset, List<Moment> moments) {
	/** Such as "Children" and their names. */
	public record Fact(String label, String text) {
	}

	public record Moment(int year, String text) {
	}

	static Leaf unknown(Ref ref) { return new Leaf(ref, "", "", List.of(), false, 0, 0, 0, List.of()); }
}
