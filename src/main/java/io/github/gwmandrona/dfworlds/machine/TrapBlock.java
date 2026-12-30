package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A plate in the floor that springs a trap on enemies. Whoever lives here knows where to step. */
abstract class TrapBlock extends BaseEntityBlock {
	static final BooleanProperty LOADED = BooleanProperty.create("loaded");
	private static final VoxelShape PLATE = Block.column(16, 0, 2);

	TrapBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(LOADED, false));
	}

	/** Whether this is something for the trap. */
	abstract boolean accepts(ItemStack stack);

	abstract void spring(ServerLevel level, BlockPos pos, TrapBlockEntity trap, LivingEntity victim);

	/** What it says when someone looks at it with an empty hand. */
	abstract String describe(TrapBlockEntity trap);

	/** What an empty hand takes out, if anything. */
	ItemStack takeOut(TrapBlockEntity trap) {
		return ItemStack.EMPTY;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LOADED);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new TrapBlockEntity(pos, state);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
		if (!level.isClientSide() && placer instanceof Player && level.getBlockEntity(pos) instanceof TrapBlockEntity trap) trap.setOwner(placer.getUUID());
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return PLATE;
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean isPrecise) {
		if (level instanceof ServerLevel land && state.getValue(LOADED) && entity instanceof LivingEntity walker && land.getBlockEntity(pos) instanceof TrapBlockEntity trap && trap.isReady(land)
				&& Foes.springs(land, pos, walker, trap.owner())) {
			spring(land, pos, trap, walker);
		}
	}

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
		if (!accepts(stack)) return InteractionResult.TRY_WITH_EMPTY_HAND;
		if (level.isClientSide()) return InteractionResult.SUCCESS;
		if (level.getBlockEntity(pos) instanceof TrapBlockEntity trap) {
			if (trap.load(stack.copyWithCount(1))) {
				stack.consume(1, player);
				level.playSound(null, pos, SoundEvents.TRIPWIRE_CLICK_ON, SoundSource.BLOCKS, 0.8F, 0.8F);
			}
			player.sendOverlayMessage(Component.literal(describe(trap)));
		}
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer && level.getBlockEntity(pos) instanceof TrapBlockEntity trap) {
			if (trap.isJammed()) {
				trap.setJammed(false);
				level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.8F, 1.2F);
				player.sendOverlayMessage(Component.literal("You free the trap. It works again."));
				return InteractionResult.SUCCESS_SERVER;
			}
			ItemStack out = player.isShiftKeyDown() ? takeOut(trap) : ItemStack.EMPTY;
			if (!out.isEmpty() && !player.addItem(out)) player.drop(out, false, Prediction.SERVER_ONLY);
			player.sendOverlayMessage(Component.literal(describe(trap)));
		}
		return InteractionResult.SUCCESS;
	}
}
