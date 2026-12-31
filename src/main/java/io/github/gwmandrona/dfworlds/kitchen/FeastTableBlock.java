package io.github.gwmandrona.dfworlds.kitchen;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A laid table. Dishes and drinks go on it, and an empty hand calls everybody around to it. */
final class FeastTableBlock extends BaseEntityBlock {
	private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 12, 0, 16, 14, 16), Block.box(1, 0, 1, 3, 12, 3), Block.box(13, 0, 1, 15, 12, 3), Block.box(1, 0, 13, 3, 12, 15), Block.box(13, 0, 13, 15, 12, 15));

	FeastTableBlock(BlockBehaviour.Properties properties) { super(properties); }

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new FeastTableBlockEntity(pos, state); }

	@Override
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		return level.isClientSide() ? null : createTickerHelper(type, Cookery.TABLE_ENTITY, (land, pos, now, table) -> table.tick((ServerLevel) land));
	}

	@Override
	protected InteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (!FeastTableBlockEntity.belongs(held)) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (player instanceof ServerPlayer host && level.getBlockEntity(pos) instanceof FeastTableBlockEntity table) table.serve(host, held);
		return InteractionResult.SUCCESS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer host && level.getBlockEntity(pos) instanceof FeastTableBlockEntity table) {
			if (host.isShiftKeyDown()) table.clear(host);
			else table.call(host);
		}
		return InteractionResult.SUCCESS;
	}
}
