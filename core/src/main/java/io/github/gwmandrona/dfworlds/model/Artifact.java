package io.github.gwmandrona.dfworlds.model;

import java.util.List;

/**
 * A named object.
 *
 * @param itemType    such as "weapon" or "book"
 * @param itemSubtype such as "battle axe", or an empty string
 * @param siteId      where it is kept, or -1
 * @param holderId    the historical figure who has it, or -1
 * @param writingIds  the {@link WrittenContent}s in it, if it is a book or scroll
 */
public record Artifact(int id, String name, String itemType, String itemSubtype, String material, String description,
		int siteId, int holderId, List<Integer> writingIds, Fields fields) {
	public Artifact(int id, String name, String itemType, String itemSubtype, String material, String description,
			int siteId, int holderId, Fields fields) {
		this(id, name, itemType, itemSubtype, material, description, siteId, holderId, List.of(), fields);
	}
}
