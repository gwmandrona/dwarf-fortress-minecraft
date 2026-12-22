package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.model.Entity;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** War and peace from the exported history. Remembers answers, because mobs ask all the time. */
public final class CivRelations implements Allegiance.Diplomacy {
	private record Pair(int low, int high) {
	}

	private final DfWorld world;
	private final WorldLookup lookup;
	private final Map<Pair, Allegiance.Relation> known = new ConcurrentHashMap<>();

	public CivRelations(DfWorld world, WorldLookup lookup) {
		this.world = world;
		this.lookup = lookup;
	}

	/** Takes any group's id, such as a town government's, and answers for the civilization it belongs to. */
	@Override
	public Allegiance.Relation between(int groupA, int groupB) {
		return known.computeIfAbsent(new Pair(Math.min(groupA, groupB), Math.max(groupA, groupB)), this::find);
	}

	private Allegiance.Relation find(Pair pair) {
		Entity first = lookup.civilizationOf(world.entity(pair.low()));
		Entity second = lookup.civilizationOf(world.entity(pair.high()));
		if (first == null || second == null) {
			return Allegiance.Relation.UNKNOWN;
		}
		if (first.id() == second.id()) {
			return Allegiance.Relation.PEACE;
		}
		return switch (lookup.relation(first, second)) {
			case AT_WAR -> Allegiance.Relation.WAR;
			case AT_PEACE -> Allegiance.Relation.PEACE;
			case UNKNOWN -> Allegiance.Relation.UNKNOWN;
		};
	}
}
