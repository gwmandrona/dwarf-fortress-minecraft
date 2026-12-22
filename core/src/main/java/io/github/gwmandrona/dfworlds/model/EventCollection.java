package io.github.gwmandrona.dfworlds.model;

import java.util.List;

/**
 * A group of events that belong together, such as a war, battle, duel or beast attack.
 *
 * @param endYear      -1 while it is still going on
 * @param aggressorId  entity id, or -1
 * @param defenderId   entity id, or -1
 * @param parentId     the collection it is part of, such as the war a battle belongs to, or -1
 */
public record EventCollection(int id, String type, String name, int startYear, int endYear, int aggressorId,
		int defenderId, int siteId, int parentId, List<Integer> eventIds, List<Integer> childIds, Fields fields) {
}
