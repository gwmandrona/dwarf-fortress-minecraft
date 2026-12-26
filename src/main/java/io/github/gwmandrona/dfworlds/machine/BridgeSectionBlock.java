package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Part of a drawbridge: planks to walk on, or a wall while it is up. */
final class BridgeSectionBlock extends SectionBlock implements SimpleWaterloggedBlock {
	static final BooleanProperty UPRIGHT = BooleanProperty.create("upright");
	static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
	private static final VoxelShape LYING = Block.box(0, 12, 0, 16, 16, 16);
	private static final VoxelShape NORTH = Block.box(0, 0, 0, 16, 16, 4), SOUTH = Block.box(0, 0, 12, 16, 16, 16), WEST = Block.box(0, 0, 0, 4, 16, 16), EAST = Block.box(12, 0, 0, 16, 16, 16);

	BridgeSectionBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(UPRIGHT, false).setValue(WATERLOGGED, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, UPRIGHT, WATERLOGGED);
	}

	@Override
	Direction root(BlockState state) {
		return state.getValue(UPRIGHT) ? Direction.DOWN : state.getValue(FACING).getOpposite();
	}

	@Override
	boolean hangsOn(BlockState state, BlockState root) {
		if (root.getBlock() instanceof DrawbridgeBlock) return root.getValue(FACING) == state.getValue(FACING);
		return root.is(this) && root.getValue(FACING) == state.getValue(FACING) && root.getValue(UPRIGHT).equals(state.getValue(UPRIGHT));
	}

	@Override
	BlockState remains(BlockState state) {
		return state.getValue(WATERLOGGED) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction side, BlockPos next, BlockState there, RandomSource random) {
		if (state.getValue(WATERLOGGED)) ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
		return super.updateShape(state, level, ticks, pos, side, next, there, random);
	}

	@Override
	protected FluidState getFluidState(BlockState state) {
		return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource() : super.getFluidState(state);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		if (!state.getValue(UPRIGHT)) return LYING;
		return switch (state.getValue(FACING)) {
			case SOUTH -> SOUTH;
			case WEST -> WEST;
			case EAST -> EAST;
			default -> NORTH;
		};
	}
}
