package io.github.gwmandrona.dfworlds.machine;

import io.github.gwmandrona.dfworlds.story.StoryModule;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

/** Gives a signal while an army or a beast attacks the place where it stands. */
final class AlarmBlock extends SignalBlock {
	private static final int LOOK_TICKS = 20;

	AlarmBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(POWERED, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(POWERED);
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		if (!level.isClientSide() && !oldState.is(this)) level.scheduleTick(pos, this, LOOK_TICKS);
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		boolean attacked = StoryModule.isUnderAttack(level, pos);
		if (attacked != state.getValue(POWERED)) signal(level, pos, state, attacked);
		if (attacked) level.playSound(null, pos, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.5F, 1.3F);
		level.scheduleTick(pos, this, LOOK_TICKS);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!level.isClientSide()) player.sendOverlayMessage(Component.literal(state.getValue(POWERED) ? "Under attack!" : "All is quiet. It gives a signal while enemies attack this place."));
		return InteractionResult.SUCCESS;
	}
}
