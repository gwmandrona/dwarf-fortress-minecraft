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
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

/** Lays a bridge out in front of it, as far as the other side. A signal pulls it up, and then it is a wall. */
final class DrawbridgeBlock extends WinchBlock {
	/** How long the bridge was when it was last pulled up, which is how high it stands. */
	static final IntegerProperty LENGTH = IntegerProperty.create("length", 0, MOST_SECTIONS);
	private static final int STEP = 4;
	private static final float CRUSH = 10, FLING = 4;

	DrawbridgeBlock(BlockBehaviour.Properties properties) {
		super(properties);
		registerDefaultState(defaultBlockState().setValue(LENGTH, 3));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(LENGTH);
	}

	@Override
	boolean isPartner(BlockState state, BlockState other) {
		return other.is(this) && other.getValue(FACING) == state.getValue(FACING);
	}

	/** Sections in a row from the winch that way. */
	private static int count(ServerLevel level, BlockPos pos, Direction way, Direction facing) {
		int count = 0;
		while (count < MOST_SECTIONS) {
			BlockState there = level.getBlockState(pos.relative(way, count + 1));
			if (!(there.getBlock() instanceof BridgeSectionBlock) || there.getValue(BridgeSectionBlock.UPRIGHT) != (way == Direction.UP) || there.getValue(FACING) != facing) break;
			count++;
		}
		return count;
	}

	@Override
	BlockState turn(ServerLevel level, BlockPos pos, BlockState state, boolean raise) {
		Direction facing = state.getValue(FACING);
		BlockState turned = super.turn(level, pos, state, raise);
		return raise ? turned.setValue(LENGTH, Math.clamp(count(level, pos, facing, facing) + count(level, pos, Direction.UP, facing), 0, MOST_SECTIONS)) : turned;
	}

	private static boolean lay(ServerLevel level, BlockPos pos, Direction facing, boolean upright) {
		BlockState there = level.getBlockState(pos);
		boolean water = there.getFluidState().isSourceOfType(Fluids.WATER);
		if (level.isOutsideBuildHeight(pos) || !there.canBeReplaced() || !water && !there.getFluidState().isEmpty() && !there.getFluidState().is(Fluids.WATER)) return false;
		return level.setBlockAndUpdate(pos, Machines.BRIDGE_SECTION.defaultBlockState().setValue(SectionBlock.FACING, facing).setValue(BridgeSectionBlock.UPRIGHT, upright)
			.setValue(BridgeSectionBlock.WATERLOGGED, water));
	}

	private static void takeAway(ServerLevel level, BlockPos pos) {
		BlockState there = level.getBlockState(pos);
		if (there.getBlock() instanceof BridgeSectionBlock section) level.setBlockAndUpdate(pos, section.remains(there));
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		Direction facing = state.getValue(FACING);
		int out = count(level, pos, facing, facing), up = count(level, pos, Direction.UP, facing);
		boolean moved = false;
		// Before anything is taken away, because a lost section asks for a slower look, and only the first call counts.
		if ((state.getValue(RAISED) ? out : up) > 0) level.scheduleTick(pos, this, STEP);
		if (state.getValue(RAISED)) {
			if (out > 0) {
				BlockPos end = pos.relative(facing, out);
				for (LivingEntity rider : level.getEntitiesOfClass(LivingEntity.class, new AABB(end).move(0, 1, 0))) {
					// Outwards, or they would land behind the wall.
					rider.setDeltaMovement(facing.getStepX() * 0.3, 0.45, facing.getStepZ() * 0.3);
					rider.syncVelocity = true;
					if (Foes.isFoe(rider, null)) Foes.harm(level, rider, FLING, null);
				}
				takeAway(level, end);
				moved = true;
			}
			if (up < state.getValue(LENGTH)) moved |= lay(level, pos.above(up + 1), facing, true);
		} else {
			if (up > 0) {
				takeAway(level, pos.above(up));
				moved = true;
			}
			if (out < MOST_SECTIONS) {
				BlockPos next = pos.relative(facing, out + 1);
				if (lay(level, next, facing, false)) {
					moved = true;
					for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, new AABB(next).deflate(0.1), e -> Foes.isFoe(e, null))) Foes.harm(level, victim, CRUSH, null);
				}
			}
		}
		if (!moved) return;
		level.playSound(null, pos, Machines.RATTLE, SoundSource.BLOCKS, 1, 0.5F);
		level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6F, 0.6F);
		level.scheduleTick(pos, this, STEP);
	}
}
