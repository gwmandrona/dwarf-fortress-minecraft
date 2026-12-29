package io.github.gwmandrona.dfworlds.job;

import io.github.gwmandrona.dfworlds.story.StoryLevel;
import java.util.Optional;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;

/** Finds places outside of towns, near and far. */
final class Wayside {
	private static final int ATTEMPTS = 24;

	private Wayside() {
	}

	/** Dry land that belongs to nobody, about this far from a place. It need not be loaded. If there is only water, that has to do. */
	static BlockPos far(StoryLevel story, int fromX, int fromZ, double angle, double spread, int distance, Random random) {
		BlockPos spot = null;
		for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
			double way = angle + (random.nextDouble() - 0.5) * spread * (1 + attempt / 4.0);
			int x = fromX + (int) Math.round(Math.cos(way) * distance), z = fromZ + (int) Math.round(Math.sin(way) * distance);
			int ground = story.ground().at(x, z);
			spot = new BlockPos(x, Math.max(ground, story.dry().at(x, z)) + 1, z);
			if (story.dry().at(x, z) <= ground && story.placeAt(x, z).isEmpty()) {
				return spot;
			}
		}
		return spot;
	}

	/** Ground to stand on within a few steps of a spot, as the world is now. Empty if that part of it is not running. */
	static Optional<BlockPos> ground(ServerLevel level, BlockPos spot, int reach) {
		for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
			BlockPos at = attempt == 0 ? spot : spot.offset(level.getRandom().nextInt(2 * reach + 1) - reach, 0, level.getRandom().nextInt(2 * reach + 1) - reach);
			if (!level.isLoaded(at) || !level.isPositionEntityTicking(at)) {
				continue;
			}
			BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at);
			if (level.getFluidState(ground.below()).isEmpty()) {
				return Optional.of(ground);
			}
		}
		return Optional.empty();
	}

	static double distance(BlockPos spot, double x, double z) {
		return Math.hypot(spot.getX() + 0.5 - x, spot.getZ() + 0.5 - z);
	}
}
