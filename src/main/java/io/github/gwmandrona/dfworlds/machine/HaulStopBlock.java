package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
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
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.BlockHitResult;

/** A rail where carts with a chest stop, load or unload at the chests beside it, and go on by themselves. */
final class HaulStopBlock extends BaseRailBlock implements EntityBlock {
	static final EnumProperty<RailShape> SHAPE = BlockStateProperties.RAIL_SHAPE_STRAIGHT;
	/** True where carts are filled, false where they are emptied. */
	static final BooleanProperty LOADS = BooleanProperty.create("loads");

	HaulStopBlock(BlockBehaviour.Properties properties) {
		super(true, properties);
		registerDefaultState(stateDefinition.any().setValue(SHAPE, RailShape.NORTH_SOUTH).setValue(LOADS, true).setValue(WATERLOGGED, false));
	}

	@Override
	public Property<RailShape> getShapeProperty() {
		return SHAPE;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(SHAPE, LOADS, WATERLOGGED);
	}

	@Override
	protected BlockState rotate(BlockState state, Rotation rotation) {
		return state.setValue(SHAPE, rotate(state.getValue(SHAPE), rotation));
	}

	@Override
	protected BlockState mirror(BlockState state, Mirror mirror) {
		return state.setValue(SHAPE, mirror(state.getValue(SHAPE), mirror));
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new HaulStopBlockEntity(pos, state);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide() || type != Machines.HAUL_STOP_ENTITY) return null;
		return (BlockEntityTicker<T>) (BlockEntityTicker<HaulStopBlockEntity>) (land, pos, now, stop) -> stop.tick((ServerLevel) land, now);
	}

	/** Only this kind of thing is loaded or unloaded here from now on. */
	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		// Carts and more rails are for building.
		if (stack.isEmpty() || !player.isShiftKeyDown() && (stack.getItem() instanceof net.minecraft.world.item.MinecartItem || Block.byItem(stack.getItem()) instanceof BaseRailBlock)) {
			return InteractionResult.TRY_WITH_EMPTY_HAND;
		}
		if (level.isClientSide()) return InteractionResult.SUCCESS;
		if (level.getBlockEntity(pos) instanceof HaulStopBlockEntity stop) {
			stop.setKind(stack.copyWithCount(1));
			player.sendOverlayMessage(Component.literal(stop.describe()));
		}
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
		if (!level.isClientSide() && level.getBlockEntity(pos) instanceof HaulStopBlockEntity stop) {
			if (player.isShiftKeyDown()) stop.setKind(ItemStack.EMPTY);
			else level.setBlock(pos, state.setValue(LOADS, !state.getValue(LOADS)), Block.UPDATE_ALL);
			player.sendOverlayMessage(Component.literal(stop.describe()));
		}
		return InteractionResult.SUCCESS;
	}
}
