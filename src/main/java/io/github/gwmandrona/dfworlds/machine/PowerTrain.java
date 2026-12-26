package io.github.gwmandrona.dfworlds.machine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Turns everything that is joined together, or stops it. Whether a part turns is kept in the block itself, so nothing is
 * worked out again until something changes. Wheels and windmills look at their water and wind now and then.
 */
final class PowerTrain {
	private static final Direction[] SIDES = Direction.values();

	private PowerTrain() {
	}

	/** Air for land that is not loaded, which then counts as the end of the line. */
	private static BlockState at(ServerLevel level, BlockPos pos) {
		LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
		return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
	}

	private static List<BlockPos> joined(ServerLevel level, BlockPos pos) {
		List<BlockPos> joined = new ArrayList<>();
		BlockState state = at(level, pos);
		if (!(state.getBlock() instanceof PowerPart part)) return joined;
		for (Direction side : SIDES) {
			if (!part.joins(state, side)) continue;
			BlockPos next = pos.relative(side);
			BlockState there = at(level, next);
			if (there.getBlock() instanceof PowerPart other && other.joins(there, side.getOpposite())) joined.add(next);
		}
		return joined;
	}

	static Power.Train<BlockPos> of(ServerLevel level, BlockPos start) {
		return Power.train(start.immutable(), pos -> joined(level, pos), pos -> {
			BlockState state = at(level, pos);
			return state.getBlock() instanceof PowerPart part && part.isEngaged(state) ? part.power(level, pos, state) : 0;
		});
	}

	/** Call when a part changed, and now and then for those that give power. */
	static void update(ServerLevel level, BlockPos start) {
		Power.Train<BlockPos> train = of(level, start);
		boolean turns = train.turns();
		for (BlockPos pos : train.parts()) {
			BlockState state = at(level, pos);
			if (!(state.getBlock() instanceof PowerPart part)) continue;
			boolean now = turns && part.isEngaged(state);
			if (state.getValue(PowerPart.TURNING) != now) {
				level.setBlock(pos, state.setValue(PowerPart.TURNING, now), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}
		}
	}

	/** Call when a part appears, disappears, or lets go of its neighbors. */
	static void disturb(Level level, BlockPos pos) {
		if (!(level instanceof ServerLevel land)) return;
		if (at(land, pos).getBlock() instanceof PowerPart) update(land, pos);
		for (Direction side : SIDES) {
			BlockPos next = pos.relative(side);
			if (at(land, next).getBlock() instanceof PowerPart) update(land, next);
		}
	}

	/** Tells a player who looks after it why it turns, or does not. */
	static void explain(ServerLevel level, BlockPos pos, Player player) {
		Power.Train<BlockPos> train = of(level, pos);
		String words = train.parts().size() > Power.MOST_PARTS ? "Too many parts are joined together."
			: train.supply() == 0 ? "No power. It needs a water wheel or a windmill that turns."
			: train.turns() ? "Turning. " + train.demand() + " of " + train.supply() + " power is in use."
			: "Too heavy. It needs " + train.demand() + " power, and gets " + train.supply() + ".";
		player.sendOverlayMessage(Component.literal(words));
	}
}
