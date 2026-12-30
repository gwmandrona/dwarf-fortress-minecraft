package io.github.gwmandrona.dfworlds.blight;

import io.github.gwmandrona.dfworlds.story.WildsScenes;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Finds cursed land and has things happen there, for the test in the real client. */
public final class CursedScenes {
	private CursedScenes() {}

	public static BlockPos land(ServerLevel level, Predicate<Blight> kind) {
		return WildsScenes.land(level, biome -> !biome.contains("ocean"), tile -> CursedLands.at(level, tile).filter(kind).isPresent());
	}

	public static boolean hasHusks(Blight blight) { return blight.cloud() != null && blight.cloud().harm() == Harm.HUSKS; }

	public static void cloud(ServerLevel level, BlockPos at) {
		Blight blight = CursedLands.at(level, at.getX(), at.getZ()).orElseThrow();
		CursedLands.place(level, at, blight.cloud().color());
	}

	public static void clear(ServerPlayer player) {
		CursedLands.call(player, null, 0);
		CursedLands.forget(player);
	}

	public static int sprout(ServerPlayer player) { return Growths.sprout(player.level(), player); }
}
