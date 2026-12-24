package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * The dimension below the land of an export. Its coordinates are those of the land above. Minecraft adds it to every
 * save, old ones too, but only a level made from an export has a way into it.
 */
public final class Underworld {
	public static final ResourceKey<Level> KEY =
		ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "underworld"));

	private Underworld() {
	}

	public static boolean is(ServerLevel level) {
		return level.dimension() == KEY;
	}

	/** The underworld of this server, or empty if a data pack took it away. */
	public static Optional<ServerLevel> of(ServerLevel land) {
		return Optional.ofNullable(land.getServer().getLevel(KEY));
	}

	/** The land above the underworld, or the level itself if it is anything else. History and standing belong to the land. */
	public static ServerLevel landOf(ServerLevel level) {
		if (!is(level)) {
			return level;
		}
		if (ExportTerrain.isExport(level.getServer().overworld())) {
			return level.getServer().overworld();
		}
		for (ServerLevel other : level.getServer().getAllLevels()) {
			if (ExportTerrain.isExport(other)) {
				return other;
			}
		}
		return level;
	}
}
