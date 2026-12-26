package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** A block that turns when power reaches it. All that is joined together turns at once, see {@link PowerTrain}. */
interface PowerPart {
	BooleanProperty TURNING = BooleanProperty.create("turning");

	/** Whether it passes power on to that side. */
	boolean joins(BlockState state, Direction side);

	/** What it gives, or below zero what it takes. */
	int power(ServerLevel level, BlockPos pos, BlockState state);

	/** False while a signal holds it still. */
	default boolean isEngaged(BlockState state) {
		return true;
	}
}
