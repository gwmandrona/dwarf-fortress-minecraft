package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.model.DfWorld;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerLevel;

/**
 * An export together with the landscape made from it. The landscape depends only on the export's name and contents, not
 * on the Minecraft seed, so the same export always gives the same land.
 */
public record ExportTerrain(DfWorld world, DfTerrain terrain) {
	private static final Map<String, ExportTerrain> LOADED = new ConcurrentHashMap<>();

	/** The export this level was generated from, or empty for any other level. */
	public static Optional<ExportTerrain> of(ServerLevel level) {
		return level.getChunkSource().getGenerator() instanceof DfChunkGenerator generator
			? Optional.of(generator.export()) : Optional.empty();
	}

	public static boolean isExport(ServerLevel level) {
		return level.getChunkSource().getGenerator() instanceof DfChunkGenerator;
	}

	static ExportTerrain load(String name) {
		return LOADED.computeIfAbsent(name, key -> {
			DfWorld world = DfWorldsMod.library().load(key);
			return new ExportTerrain(world, new DfTerrain(world, key.hashCode()));
		});
	}
}
