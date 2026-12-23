package io.github.gwmandrona.dfworlds.travel;

import io.github.gwmandrona.dfworlds.geo.SurfaceHeight;
import io.github.gwmandrona.dfworlds.terrain.Column;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Finds places under the open sky where someone can be put without harm. */
public final class SafeGround {
	private static final int STEP = 8;

	private SafeGround() {
	}

	/** Open ground at most this many blocks away, and no roof if there is anything else. Loads the chunks it looks at. */
	public static Optional<BlockPos> near(ServerLevel level, SurfaceHeight ground, int x, int z, int reach) {
		Predicate<BlockPos> safe = pos -> canStand(level, pos);
		return nearest(level, x, z, reach, safe.and(pos -> Math.abs(pos.getY() - 1 - ground.at(pos.getX(), pos.getZ())) <= 1))
			.or(() -> nearest(level, x, z, reach, safe));
	}

	/** The first dry land around a spot, judged by the map alone, so nothing has to be loaded. */
	static Optional<BlockPos> dryLand(DfTerrain terrain, int x, int z, int reach) {
		for (int ring = 0; ring <= reach; ring += STEP) {
			for (int dz = -ring; dz <= ring; dz += STEP) {
				for (int dx = -ring; dx <= ring; dx += STEP) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
						continue;
					}
					Column column = terrain.column(x + dx, z + dz);
					if (!column.isWater() && column.feature() != Column.Feature.CRATER) {
						return Optional.of(new BlockPos(x + dx, column.surfaceY(), z + dz));
					}
				}
			}
		}
		return Optional.empty();
	}

	private static Optional<BlockPos> nearest(ServerLevel level, int x, int z, int reach, Predicate<BlockPos> test) {
		for (int ring = 0; ring <= reach; ring++) {
			for (int dz = ring; dz >= -ring; dz--) {
				for (int dx = -ring; dx <= ring; dx++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) == ring) {
						BlockPos pos = top(level, x + dx, z + dz);
						if (test.test(pos)) {
							return Optional.of(pos);
						}
					}
				}
			}
		}
		return Optional.empty();
	}

	/** The first block above everything but leaves. */
	public static BlockPos top(ServerLevel level, int x, int z) {
		// Asking for the chunk makes sure that it exists, town and all.
		return new BlockPos(x, level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1, z);
	}

	private static boolean canStand(ServerLevel level, BlockPos pos) {
		BlockState floor = level.getBlockState(pos.below());
		return floor.isFaceSturdy(level, pos.below(), Direction.UP) && !floor.is(Blocks.MAGMA_BLOCK) && !floor.is(BlockTags.CAMPFIRES)
			&& isFree(level, pos) && isFree(level, pos.above());
	}

	private static boolean isFree(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty() && !state.is(BlockTags.FIRE)
			&& !state.is(Blocks.SWEET_BERRY_BUSH) && !state.is(Blocks.WITHER_ROSE) && !state.is(Blocks.POWDER_SNOW);
	}
}
