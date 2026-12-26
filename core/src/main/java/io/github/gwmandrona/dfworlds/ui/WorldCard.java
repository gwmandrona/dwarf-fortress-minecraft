package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.embark.People;
import io.github.gwmandrona.dfworlds.embark.Peoples;
import io.github.gwmandrona.dfworlds.embark.Setting;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.story.History;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Residents;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * What a player sees of a world before they choose it.
 *
 * @param peoples who still has living towns, those with the most towns first
 * @param figures everyone whom its history names, dead or alive
 * @param events how many things happened that its history tells of
 * @param blocks how many Minecraft blocks it is across
 */
public record WorldCard(Setting setting, List<String> peoples, int figures, int events, int blocks, WorldSketch sketch) {
	/** Takes a few seconds for a large world. */
	public static WorldCard of(DfWorld world) {
		History history = new History(world);
		Peoples peoples = new Peoples(history, new Residents(history));
		Set<String> kinds = new LinkedHashSet<>();
		for (People people : peoples.living()) {
			kinds.add(Names.people(people.race()));
		}
		return new WorldCard(peoples.setting(), List.copyOf(kinds), world.figures().size(), world.events().size(),
			Math.max(world.width(), world.height()) * WorldScale.of(world).blocksPerTile(), WorldSketch.of(world, new DfTerrain(world, 0)));
	}
}
