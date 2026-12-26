package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Part of a gate that hangs under a floodgate. */
final class GateSectionBlock extends SectionBlock {
	private static final VoxelShape ACROSS_Z = Block.box(0, 0, 5, 16, 16, 11), ACROSS_X = Block.box(5, 0, 0, 11, 16, 16);

	GateSectionBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	Direction root(BlockState state) {
		return Direction.UP;
	}

	@Override
	boolean hangsOn(BlockState state, BlockState root) {
		return root.is(this) || root.getBlock() instanceof FloodgateBlock;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(FACING).getAxis() == Direction.Axis.Z ? ACROSS_Z : ACROSS_X;
	}
}
