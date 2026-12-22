package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/** The export behind the current game, with the lookups that creatures need. */
record ExportedWorld(DfWorld world, WorldLookup lookup, CivRelations relations) {
	private static ExportedWorld current;

	static void init() {
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> forget());
	}

	/** Chosen once per game, because mobs ask many times a second and finding the export reads the disk. */
	static synchronized ExportedWorld get() {
		if (current == null) {
			DfWorld world = DfWorldsMod.world();
			WorldLookup lookup = new WorldLookup(world);
			current = new ExportedWorld(world, lookup, new CivRelations(world, lookup));
		}
		return current;
	}

	private static synchronized void forget() {
		current = null;
	}
}
