package io.github.gwmandrona.dfworlds.machine;

import java.util.ArrayDeque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;

/** Moves a gate or a bridge, one section after the other. Those that stand side by side move as one, so one lever is enough. */
abstract class WinchBlock extends Block {
	static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	/** True while a signal holds the gate open, or the bridge up. */
	static final BooleanProperty RAISED = BooleanProperty.create("raised");
	/** The most sections that hang on one winch. */
	static final int MOST_SECTIONS = 8;
	private static final int MOST_WINCHES = 32;

	WinchBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(RAISED, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, RAISED);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.rotate(mirror.getRotation(state.getValue(FACING)));
	}

	/** Whether two winches beside each other move as one. */
	abstract boolean isPartner(BlockState state, BlockState other);

	/** Whatever has to be remembered before it turns around. */
	BlockState turn(ServerLevel level, BlockPos pos, BlockState state, boolean raise) {
		return state.setValue(RAISED, raise);
	}

	private Set<BlockPos> group(ServerLevel level, BlockPos pos, BlockState state) {
		Direction along = state.getValue(FACING).getClockWise();
		Set<BlockPos> group = new LinkedHashSet<>(List.of(pos));
		Queue<BlockPos> open = new ArrayDeque<>(group);
		while (!open.isEmpty() && group.size() < MOST_WINCHES) {
			BlockPos at = open.remove();
			for (Direction side : List.of(along, along.getOpposite())) {
				BlockPos next = at.relative(side);
				if (level.isLoaded(next) && isPartner(state, level.getBlockState(next)) && group.add(next)) open.add(next);
			}
		}
		return group;
	}

	/** Looks for a signal at every winch of the row, and sets all of them in motion if they have to move. */
	private void heed(ServerLevel level, BlockPos pos, BlockState state) {
		Set<BlockPos> group = group(level, pos, state);
		boolean raise = group.stream().anyMatch(level::hasNeighborSignal);
		for (BlockPos winch : group) {
			BlockState there = level.getBlockState(winch);
			if (there.getValue(RAISED) != raise) level.setBlock(winch, turn(level, winch, there, raise), Block.UPDATE_CLIENTS);
			level.scheduleTick(winch, this, 2);
		}
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, Orientation orientation, boolean movedByPiston) {
		// Its own sections come and go all the time.
		if (level instanceof ServerLevel land && !(block instanceof SectionBlock)) heed(land, pos, state);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		if (level instanceof ServerLevel land && !oldState.is(this)) heed(land, pos, state);
	}
}
