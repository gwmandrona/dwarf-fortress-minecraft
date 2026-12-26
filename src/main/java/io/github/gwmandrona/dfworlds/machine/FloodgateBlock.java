package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Lets a gate down below it that holds back water, lava and enemies. A signal pulls it up. */
final class FloodgateBlock extends WinchBlock {
	private static final int STEP = 3;
	private static final float CRUSH = 10;

	FloodgateBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	boolean isPartner(BlockState state, BlockState other) {
		return other.is(this) && other.getValue(FACING).getAxis() == state.getValue(FACING).getAxis();
	}

	private static boolean isGate(BlockState state) {
		return state.getBlock() instanceof GateSectionBlock;
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		int hanging = 0;
		while (hanging < MOST_SECTIONS && isGate(level.getBlockState(pos.below(hanging + 1)))) hanging++;
		if (state.getValue(RAISED)) {
			if (hanging == 0) return;
			// First, because the lost section asks for a slower look, and only the first call counts.
			level.scheduleTick(pos, this, STEP);
			level.setBlockAndUpdate(pos.below(hanging), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
		} else {
			BlockPos next = pos.below(hanging + 1);
			if (hanging == MOST_SECTIONS || level.isOutsideBuildHeight(next) || !level.getBlockState(next).canBeReplaced()) return;
			level.setBlockAndUpdate(next, Machines.GATE_SECTION.defaultBlockState().setValue(SectionBlock.FACING, state.getValue(FACING)));
			for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(next).deflate(0.1), e -> Foes.isFoe(e, null))) Foes.harm(level, victim, CRUSH, null);
		}
		level.playSound(null, pos, Machines.RATTLE, SoundSource.BLOCKS, 1, 0.6F);
		level.scheduleTick(pos, this, STEP);
	}
}
