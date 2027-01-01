package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;

/**
 * An export, or a world that the mod made, together with the landscape made from it. The landscape depends only on the export's name and contents, not
 * on the Minecraft seed, so the same export always gives the same land. A save that began without the export's rock
 * layers keeps its made-up rock if they are added later.
 */
public record ExportTerrain(DfWorld world, DfTerrain terrain) {
	private record Key(String name, boolean realRock, int land) {
	}

	private static final Map<Key, ExportTerrain> LOADED = new ConcurrentHashMap<>();

	/** The export this level was generated from, or empty for any other level. */
	public static Optional<ExportTerrain> of(ServerLevel level) {
		return level.getChunkSource().getGenerator() instanceof DfChunkGenerator generator
			? Optional.of(generator.export()) : Optional.empty();
	}

	public static boolean isExport(ServerLevel level) {
		return level.getChunkSource().getGenerator() instanceof DfChunkGenerator;
	}

	static ExportTerrain load(String name, boolean realRock, int land) {
		// There is no end to new worlds, so only the one in use stays in memory.
		if (ExportLibrary.isNew(name)) LOADED.keySet().removeIf(key -> ExportLibrary.isNew(key.name) && !key.name.equals(name));
		return LOADED.computeIfAbsent(new Key(name, realRock, land), key -> {
			DfWorld world = DfWorldsMod.library().load(name);
			if (realRock && world.geology().isEmpty()) {
				throw new IllegalStateException("This save was made with the rock layers of the Dwarf Fortress export \"" + name
					+ "\", but its geology.csv is gone. Put the file back.");
			}
			return new ExportTerrain(world, new DfTerrain(world, name.hashCode(), realRock, land));
		});
	}
}
