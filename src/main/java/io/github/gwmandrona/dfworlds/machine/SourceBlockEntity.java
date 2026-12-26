package io.github.gwmandrona.dfworlds.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Saves nothing. It is there so that a player's game can draw a wheel or sails around the hub. */
public final class SourceBlockEntity extends BlockEntity {
	/** Degrees per tick at full speed. */
	private static final float SPEED = 3;
	/** Share of the way to full speed, or back to rest, in each tick. */
	private static final float INERTIA = 0.08F;

	private float speed;
	private float angle;
	private long seenAt = -1;

	SourceBlockEntity(BlockPos pos, BlockState state) {
		super(Machines.SOURCE, pos, state);
	}

	public boolean isWindmill() {
		return getBlockState().getBlock() instanceof WindmillBlock;
	}

	public Direction facing() {
		return getBlockState().getValue(SourceBlock.FACING);
	}

	/** How far it has turned by now, in degrees. It takes a moment to start and to stop. Only for drawing. */
	public float angle(float partialTicks) {
		long now = level.getGameTime();
		float full = getBlockState().getValue(PowerPart.TURNING) ? isWindmill() ? SPEED : SPEED * 0.6F : 0;
		if (seenAt < 0 || now - seenAt > 100) {
			// Nobody looked for a while.
			speed = full;
			angle = full == 0 ? angle : (now % 10_000) * full % 360;
			seenAt = now;
		}
		while (seenAt < now) {
			seenAt++;
			speed += (full - speed) * INERTIA;
			angle = (angle + speed) % 360;
		}
		return angle + speed * partialTicks;
	}
}
