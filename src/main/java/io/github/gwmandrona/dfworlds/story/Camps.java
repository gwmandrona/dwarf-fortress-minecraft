package io.github.gwmandrona.dfworlds.story;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The fires and tents that armies put up for a rest. They stand on open ground only, and once the army is gone and nobody
 * looks, whatever is still as the mod put it is taken away.
 */
final class Camps {
	/** How far the tents stand from the fire. */
	private static final int AROUND = 8;
	/** Nobody sees a camp vanish from this far away. */
	private static final int UNSEEN = 64;
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private Camps() {}

	/** Puts up what fits around this block. Gives the place of the fire, or of its missing. */
	static BlockPos pitch(ServerLevel level, StoryLevel story, ArmyData data, ArmyData.Army army, BlockPos middle) {
		DyeColor color = Spoils.colorOf(story, army.orders.civ());
		put(level, data, army, Map.of(middle, Blocks.CAMPFIRE.defaultBlockState()));
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos foot = ground(level, middle.relative(side, AROUND));
			if (side == Direction.from2DDataValue(Math.floorMod(army.id, 4))) {
				put(level, data, army, Map.of(foot, Blocks.BANNER.pick(color).defaultBlockState()));
			} else {
				put(level, data, army, tent(foot, side, color));
			}
		}
		return middle;
	}

	/** Two walls that lean against each other, open towards the fire. */
	private static Map<BlockPos, BlockState> tent(BlockPos foot, Direction out, DyeColor color) {
		BlockState cloth = Blocks.WOOL.pick(color).defaultBlockState(), plain = Blocks.WOOL.pick(DyeColor.WHITE).defaultBlockState();
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		Direction aside = out.getClockWise();
		for (int depth = 0; depth < 3; depth++) {
			BlockPos row = foot.relative(out, depth);
			for (int end = -1; end <= 1; end += 2) {
				blocks.put(row.relative(aside, 2 * end), plain);
				blocks.put(row.relative(aside, end).above(), plain);
			}
			blocks.put(row.above(2), cloth);
		}
		return blocks;
	}

	/** All of it, or nothing if the ground is not level and open there. */
	private static void put(ServerLevel level, ArmyData data, ArmyData.Army army, Map<BlockPos, BlockState> blocks) {
		int floor = blocks.keySet().stream().mapToInt(BlockPos::getY).min().orElseThrow();
		for (BlockPos pos : blocks.keySet()) {
			BlockState there = level.getBlockState(pos);
			if (!there.canBeReplaced() || !there.getFluidState().isEmpty()) return;
			if (!Doorsteps.isNatural(level.getBlockState(new BlockPos(pos.getX(), floor - 1, pos.getZ())))) return;
		}
		blocks.forEach((pos, state) -> {
			level.setBlock(pos, state, QUIETLY);
			data.tents.add(new ArmyData.Tent(army.id, pos.immutable(), level.getBlockState(pos)));
		});
		data.setDirty();
	}

	private static BlockPos ground(ServerLevel level, BlockPos pos) {
		return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
	}

	/** Clears the camps of armies that have moved on. */
	static void clear(ServerLevel level, ArmyData data) {
		for (Iterator<ArmyData.Tent> all = data.tents.iterator(); all.hasNext();) {
			ArmyData.Tent tent = all.next();
			BlockPos pos = tent.pos();
			if (data.armies.stream().anyMatch(a -> a.id == tent.army() && !a.isMarching()) || !level.isLoaded(pos)
				|| level.getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), UNSEEN, false) != null) continue;
			// A fire may have burned out, but it is still the one that was put there.
			if (level.getBlockState(pos).is(tent.state().getBlock())) level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
			all.remove();
			data.setDirty();
		}
	}
}
