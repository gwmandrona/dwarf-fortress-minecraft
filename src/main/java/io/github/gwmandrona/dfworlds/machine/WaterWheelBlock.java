package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/** Turns wherever water flows past it, and in any river. The wheel is three blocks wide and high. */
final class WaterWheelBlock extends SourceBlock {
	WaterWheelBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	public boolean joins(BlockState state, Direction side) {
		return side.getAxis() == state.getValue(FACING).getAxis();
	}

	@Override
	Yield gain(ServerLevel level, BlockPos pos, BlockState state) {
		Direction along = state.getValue(FACING).getClockWise();
		boolean flows = false, stands = false;
		for (int out = -1; out <= 1; out++) {
			for (int up = -1; up <= 1; up++) {
				if (out == 0 && up == 0) continue;
				BlockPos at = pos.relative(along, out).above(up);
				if (!isFree(level, at)) return new Yield(0, "Something is in the way of the wheel. It needs 3 by 3 blocks of room.");
				FluidState water = level.getFluidState(at);
				if (!water.is(FluidTags.WATER)) continue;
				if (water.isSource()) stands = true;
				else flows = true;
			}
		}
		if (flows || stands && level.getBiome(pos).is(BiomeTags.IS_RIVER)) return new Yield(Power.WATER_WHEEL, "");
		return new Yield(0, stands ? "The water here stands still. The wheel needs a river, or water that flows." : "No water reaches the wheel.");
	}
}
