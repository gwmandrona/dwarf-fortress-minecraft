package io.github.gwmandrona.dfworlds.model;

/**
 * A named object.
 *
 * @param itemType    such as "weapon" or "book"
 * @param itemSubtype such as "battle axe", or an empty string
 * @param siteId      where it is kept, or -1
 * @param holderId    the historical figure who has it, or -1
 */
public record Artifact(int id, String name, String itemType, String itemSubtype, String material, String description,
		int siteId, int holderId, Fields fields) {
}
