package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A pressure plate that can tell enemies from friends, or feel water and lava. */
final class PlateBlock extends SignalBlock {
	/** Minecraft's own way of keeping the word for it in the block. */
	enum Mode implements net.minecraft.util.StringRepresentable {
		ENEMIES, ANYONE, WATER, LAVA;

		Trigger trigger() {
			return Trigger.valueOf(name());
		}

		Mode next() {
			return valueOf(trigger().next().name());
		}

		@Override
		public String getSerializedName() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	static final EnumProperty<Mode> MODE = EnumProperty.create("mode", Mode.class);
	private static final VoxelShape PLATE = Block.column(14, 0, 1);
	private static final int HOLD = 20;

	PlateBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(MODE, Mode.ENEMIES).setValue(POWERED, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(MODE, POWERED);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return PLATE;
	}

	private static boolean isPressed(Level level, BlockPos pos, Mode mode) {
		if (mode.trigger().feelsSteps()) {
			AABB above = new AABB(pos.getX() + 0.06, pos.getY(), pos.getZ() + 0.06, pos.getX() + 0.94, pos.getY() + 0.5, pos.getZ() + 0.94);
			return !level.getEntitiesOfClass(LivingEntity.class, above, e -> e.isAlive() && !e.isSpectator() && (mode == Mode.ANYONE || Foes.isFoe(e, null))).isEmpty();
		}
		for (Direction side : Direction.values()) {
			if (side == Direction.DOWN) continue;
			FluidState fluid = level.getFluidState(pos.relative(side));
			if (fluid.is(mode == Mode.WATER ? FluidTags.WATER : FluidTags.LAVA)) return true;
		}
		return false;
	}

	private void check(Level level, BlockPos pos, BlockState state) {
		boolean pressed = isPressed(level, pos, state.getValue(MODE));
		if (pressed != state.getValue(POWERED)) {
			signal(level, pos, state, pressed);
			level.playSound(null, pos, pressed ? SoundEvents.TRIPWIRE_CLICK_ON : SoundEvents.TRIPWIRE_CLICK_OFF, SoundSource.BLOCKS, 0.5F, 0.7F);
		}
		// Steps are only felt when they come, so someone has to look when they go.
		if (pressed && state.getValue(MODE).trigger().feelsSteps()) level.scheduleTick(pos, this, HOLD);
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean isPrecise) {
		if (!level.isClientSide() && !state.getValue(POWERED) && state.getValue(MODE).trigger().feelsSteps() && entity instanceof LivingEntity) check(level, pos, state);
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		check(level, pos, state);
	}

	@Override
	protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, Orientation orientation, boolean movedByPiston) {
		// Not at once, because the change of the signal comes back here.
		if (!level.isClientSide() && !state.getValue(MODE).trigger().feelsSteps()) level.scheduleTick(pos, this, 2);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		if (!level.isClientSide() && !oldState.is(this)) level.scheduleTick(pos, this, 2);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!level.isClientSide()) {
			Mode next = state.getValue(MODE).next();
			level.setBlockAndUpdate(pos, state.setValue(MODE, next));
			level.scheduleTick(pos, this, 2);
			player.sendOverlayMessage(Component.literal(next.trigger().title() + ": " + next.trigger().effect()));
		}
		return InteractionResult.SUCCESS;
	}
}
