package io.github.gwmandrona.dfworlds.model;

import java.util.List;

/**
 * A named building within a site.
 *
 * @param id            unique only within its site
 * @param entityId      the entity that runs it, or -1
 * @param deityId       the historical figure worshipped in it, or -1
 * @param inhabitantIds historical figures who live in it
 */
public record Structure(int id, String type, String name, String nativeName, int entityId, int deityId,
		List<Integer> inhabitantIds, Fields fields) {
}
