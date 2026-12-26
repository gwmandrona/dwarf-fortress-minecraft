package io.github.gwmandrona.dfworlds.story;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Places to look at the sample world's settlements from, for pictures in the real client. */
public final class TownScenes {
	private TownScenes() {}

	public static void above(ServerPlayer player, int site, int dx, int dz, int up) { GrowthScenes.lookAt(player, site, dx, dz, up); }

	/** On the ground, from one place in a town towards another, both seen from its middle. */
	public static void street(ServerPlayer player, int site, int fromX, int fromZ, int toX, int toZ, int up) {
		StoryLevel.PlacedSite place = place(player.level(), site);
		int x = place.centerX() + fromX, z = place.centerZ() + fromZ;
		stand(player, x, player.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + up, z, toX - fromX, toZ - fromZ, 0);
	}

	/** In the halls under a mountain. */
	public static void hall(ServerPlayer player, int site, int fromX, int up, int fromZ, int toX, int toZ, float pitch) {
		StoryLevel.PlacedSite place = place(player.level(), site);
		stand(player, place.centerX() + fromX, place.hallY() + up, place.centerZ() + fromZ, toX - fromX, toZ - fromZ, pitch);
	}

	private static void stand(ServerPlayer player, int x, double y, int z, int dx, int dz, float pitch) {
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		player.teleportTo(player.level(), x + 0.5, y, z + 0.5, Set.of(), (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch, true);
	}

	public static String about(ServerLevel level, int site) {
		StoryLevel.PlacedSite place = place(level, site);
		return place.site().type() + " at " + new BlockPos(place.centerX(), 0, place.centerZ()).toShortString() + " " + place.plan().plots();
	}

	private static StoryLevel.PlacedSite place(ServerLevel level, int site) { return StoryModule.livingOf(level).orElseThrow().story().place(site).orElseThrow(); }
}
