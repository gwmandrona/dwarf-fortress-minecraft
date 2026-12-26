package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;

/** Lets a screw down into water or lava below it, and lifts it out in front. A signal stops it. */
final class PumpBlock extends BaseEntityBlock implements PowerPart {
	/** Where it pours. */
	static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
	static final BooleanProperty POWERED = BlockStateProperties.POWERED;

	PumpBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(TURNING, false).setValue(POWERED, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, TURNING, POWERED);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection()).setValue(POWERED, context.getLevel().hasNeighborSignal(context.getClickedPos()));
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
	public boolean joins(BlockState state, Direction side) {
		return side != Direction.DOWN && side != state.getValue(FACING);
	}

	@Override
	public int power(ServerLevel level, BlockPos pos, BlockState state) {
		return -Power.PUMP;
	}

	@Override
	public boolean isEngaged(BlockState state) {
		return !state.getValue(POWERED);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new PumpBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() ? null : createTickerHelper(type, Machines.PUMP_ENTITY, (land, pos, now, pump) -> pump.tick((ServerLevel) land, now));
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, Orientation orientation, boolean movedByPiston) {
		if (level.isClientSide()) return;
		boolean powered = level.hasNeighborSignal(pos);
		if (powered == state.getValue(POWERED)) return;
		level.setBlock(pos, state.setValue(POWERED, powered), Block.UPDATE_CLIENTS);
		PowerTrain.disturb(level, pos);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		if (!oldState.is(this)) PowerTrain.disturb(level, pos);
	}

	@Override
	protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
		PowerTrain.disturb(level, pos);
	}

	/** An empty hand looks at it. While sneaking, it changes what the pump does. */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level instanceof ServerLevel land && level.getBlockEntity(pos) instanceof PumpBlockEntity pump) {
			if (player.isShiftKeyDown()) {
				pump.change(land, pump.mode().next());
				player.sendOverlayMessage(Component.literal(pump.mode().title() + ": " + pump.mode().effect()));
			} else if (state.getValue(POWERED)) {
				player.sendOverlayMessage(Component.literal("A signal holds it still."));
			} else if (!state.getValue(TURNING)) {
				PowerTrain.explain(land, pos, player);
			} else {
				player.sendOverlayMessage(Component.literal(pump.mode().title() + ". " + pump.news() + " Sneak and use it to change what it does."));
			}
		}
		return InteractionResult.SUCCESS;
	}
}
