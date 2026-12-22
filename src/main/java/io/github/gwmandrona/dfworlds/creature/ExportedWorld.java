package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.geo.WorldLookup;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;

/** The export a level was made from, with the lookups that creatures need. */
record ExportedWorld(DfWorld world, WorldLookup lookup, CivRelations relations) {
	private static final Map<ServerLevel, ExportedWorld> BY_LEVEL = new WeakHashMap<>();

	/** Kept for each level, because mobs ask many times a second. */
	static synchronized ExportedWorld of(ServerLevel level) {
		return BY_LEVEL.computeIfAbsent(level, key -> {
			// Only tests turn creature behavior on in a level that was not made from an export.
			DfWorld world = ExportTerrain.of(key).map(ExportTerrain::world).orElseGet(DfWorldsMod::world);
			WorldLookup lookup = new WorldLookup(world);
			return new ExportedWorld(world, lookup, new CivRelations(world, lookup));
		});
	}
}
