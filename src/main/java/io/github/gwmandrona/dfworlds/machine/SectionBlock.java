package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** A piece of a gate or a bridge. It falls apart when it hangs on nothing, and its winch replaces it when it is lost. */
abstract class SectionBlock extends Block {
	static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	private static final int MEND = 20;

	SectionBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	/** Towards the winch. */
	abstract Direction root(BlockState state);

	abstract boolean hangsOn(BlockState state, BlockState root);

	/** What is there once it is gone. */
	BlockState remains(BlockState state) {
		return Blocks.AIR.defaultBlockState();
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos next, BlockState there, RandomSource random) {
		if (side == root(state) && !hangsOn(state, there)) return remains(state);
		return super.updateShape(state, level, ticks, pos, side, next, there, random);
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		BlockPos at = pos;
		for (int i = 0; i <= WinchBlock.MOST_SECTIONS; i++) {
			at = at.relative(root(state));
			if (level.getBlockState(at).getBlock() instanceof WinchBlock winch) {
				level.scheduleTick(at, winch, MEND);
				return;
			}
		}
	}
}
