package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** Turns under the open sky, and faster high up or in the rain. Its sails are seven blocks wide and high. */
final class WindmillBlock extends SourceBlock {
	private static final int REACH = 3;

	WindmillBlock(BlockBehaviour.Properties properties) {
		super(properties);
	}

	@Override
	public boolean joins(BlockState state, Direction side) {
		return side == state.getValue(FACING).getOpposite();
	}

	@Override
	Yield gain(ServerLevel level, BlockPos pos, BlockState state) {
		BlockPos front = pos.relative(state.getValue(FACING));
		Direction along = state.getValue(FACING).getClockWise();
		if (!level.canSeeSky(front.above(REACH))) return new Yield(0, "There is no wind here. The sails need the open sky above them.");
		for (int out = -REACH; out <= REACH; out++) {
			for (int up = -REACH; up <= REACH; up++) {
				if (!isFree(level, front.relative(along, out).above(up))) return new Yield(0, "Something is in the way of the sails. They need 7 by 7 blocks of room.");
			}
		}
		return new Yield(Power.wind(pos.getY() - level.getSeaLevel(), level.isRaining()), "");
	}
}
