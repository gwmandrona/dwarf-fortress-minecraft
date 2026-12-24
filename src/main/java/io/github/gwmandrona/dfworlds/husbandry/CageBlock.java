package io.github.gwmandrona.dfworlds.husbandry;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A trap that folds up around the first wild animal that steps on it. Then it is a cage, and can be carried around with the animal inside. */
final class CageBlock extends BaseEntityBlock {
	static final BooleanProperty CLOSED = BooleanProperty.create("closed");
	private static final VoxelShape PLATE = Block.column(16, 0, 2);

	CageBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(CLOSED, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(CLOSED);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new CageBlockEntity(pos, state);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(CLOSED, context.getItemInHand().has(DataComponents.BLOCK_ENTITY_DATA));
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
		if (!level.isClientSide() && placer instanceof Player && level.getBlockEntity(pos) instanceof CageBlockEntity cage) {
			cage.setTrapper(placer.getUUID());
		}
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(CLOSED) ? Shapes.block() : PLATE;
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean isPrecise) {
		if (level instanceof ServerLevel land && !state.getValue(CLOSED) && entity instanceof Mob mob && Cages.isPrey(mob)) {
			Cages.shut(land, pos, mob);
		}
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (player instanceof ServerPlayer trainer && level.getBlockEntity(pos) instanceof CageBlockEntity cage && Cages.feed(trainer, cage, stack)) {
			return InteractionResult.SUCCESS_SERVER;
		}
		return InteractionResult.TRY_WITH_EMPTY_HAND;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!state.getValue(CLOSED)) {
			return InteractionResult.PASS;
		}
		if (player instanceof ServerPlayer visitor && level.getBlockEntity(pos) instanceof CageBlockEntity cage) {
			if (cage.isEmpty()) {
				Cages.setAgain(visitor.level(), pos);
			} else {
				AnimalTalk.at(visitor, pos);
			}
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
		return List.of(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof CageBlockEntity cage ? Cages.packed(cage) : new ItemStack(this));
	}

	/** In creative mode nothing drops, but an animal should not be lost by accident. */
	@Override
	public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
		if (!level.isClientSide() && player.hasInfiniteMaterials() && level.getBlockEntity(pos) instanceof CageBlockEntity cage && !cage.isEmpty()) {
			popResource(level, pos, Cages.packed(cage));
		}
		return super.playerWillDestroy(level, pos, state, player);
	}

	@Override
	protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
		return includeData && level.getBlockEntity(pos) instanceof CageBlockEntity cage ? Cages.packed(cage) : new ItemStack(this);
	}
}
