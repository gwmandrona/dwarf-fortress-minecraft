package io.github.gwmandrona.dfworlds.ship;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Has a crew shoot at another ship. */
final class Gunnery {
	private static final double RANGE = 52, CLOSE = 9;
	/** One in so many ticks, a crew with a wound ballista shoots. */
	private static final int HASTE = 45;
	private static final float SPREAD = 3.2F;

	private Gunnery() {}

	/** True if a bolt flew. */
	static boolean shoot(ServerLevel level, Ship ship, Ship target, List<Mob> crew) {
		if (crew.isEmpty() || target.hull() == null || target.isSinking() || level.getRandom().nextInt(HASTE) != 0) return false;
		Hull hull = ship.hull();
		for (BlockPos cell : BlockPos.betweenClosed(0, 0, 0, hull.sizeX - 1, hull.sizeY - 1, hull.sizeZ - 1)) {
			BlockState state = hull.getBlockState(cell);
			if (!state.is(ShipBlocks.BALLISTA) || !state.getValue(BallistaBlock.WOUND)) continue;
			Vec3 from = ship.toWorld(Vec3.atCenterOf(cell)).add(0, 0.5, 0);
			Vec3 to = target.position().add(target.outward(new Vec3(0, target.hull().waterline + 1.4, (level.getRandom().nextDouble() - 0.5) * target.hull().sizeZ * 0.7)));
			double away = to.subtract(from).horizontalDistance();
			if (away > RANGE || away < CLOSE) continue;
			// Where she will be by then, and higher, because bolts fall.
			double ticks = away / Bolt.SPEED;
			to = to.add(target.outward(new Vec3(0, 0, target.speed() * ticks))).add(0, 0.025 * ticks * ticks, 0);
			Vec3 way = to.subtract(from).normalize();
			if (!BallistaBlock.covers(ship.outward(Vec3.atLowerCornerOf(state.getValue(BallistaBlock.FACING).getUnitVec3i())), way)) continue;
			Bolt.shoot(level, crew.getFirst(), from, way, SPREAD);
			ship.unwind(cell.immutable());
			return true;
		}
		return false;
	}
}
