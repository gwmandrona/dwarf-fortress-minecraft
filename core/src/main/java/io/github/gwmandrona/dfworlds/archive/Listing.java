package io.github.gwmandrona.dfworlds.archive;

import java.util.List;

/**
 * Part of what stands on a {@link Shelf}, the best remembered first.
 *
 * @param offset how many come before the first of these
 * @param total  of all that match, with or without being in this part
 */
public record Listing(Shelf shelf, String query, int offset, int total, List<Entry> entries) {
	/** @param detail such as "dwarf, queen, died 134" */
	public record Entry(Ref ref, String name, String detail) {
	}
}
