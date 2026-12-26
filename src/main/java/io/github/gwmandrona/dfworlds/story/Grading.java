package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Brick;
import io.github.gwmandrona.dfworlds.building.Drawing;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Stuff;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Fits a building into a slope: a plinth where the land falls away, and banks that rise or fall one block for each step from its walls. */
final class Grading {
	private static final BlockState AIR = Blocks.AIR.defaultBlockState();
	/** Open space above roofs, where hills would otherwise poke through. */
	private static final int HEADROOM = 4;
	private static final int BANK = 4;

	private Grading() {}

	@FunctionalInterface
	interface Bounds { boolean covers(int x, int z); }

	static void lay(StoryLevel level, StoryLevel.PlacedPlot placed, Bounds bounds, BiConsumer<BlockPos, BlockState> out) {
		TownPlan.Plot plot = placed.plot();
		Look look = plot.look();
		Drawing drawing = Drawings.whole(plot);
		BlockState turf = Masonry.state(look, Brick.of(Stuff.TURF)), earth = Masonry.state(look, Brick.of(Stuff.EARTH)), base = Masonry.state(look, Brick.of(Stuff.BASE));
		int floor = placed.floorY(), top = floor + drawing.top();
		for (int east = -plot.reachX() - BANK; east <= plot.reachX() + BANK; east++) {
			for (int south = -plot.reachZ() - BANK; south <= plot.reachZ() + BANK; south++) {
				int x = placed.x() + east, z = placed.z() + south;
				if (!bounds.covers(x, z)) continue;
				int away = Math.max(Math.abs(east) - plot.reachX(), Math.abs(south) - plot.reachZ()), ground = level.ground().at(x, z);
				if (away > 0) {
					if (level.isOnPlot(x, z) || level.dry().at(x, z) > ground) continue;
					int highest = floor + away - 1, lowest = floor - away;
					// People have to get past, so a street stays where it is, or is cut into the slope.
					boolean street = level.isStreet(new BlockPos(x, ground, z), 0);
					if (ground > highest) {
						for (int y = highest + 1; y <= ground + 1; y++) out.accept(new BlockPos(x, y, z), AIR);
						out.accept(new BlockPos(x, highest, z), street ? Commons.paving(look, x, z) : turf);
					}
					if (street) continue;
					for (int y = ground; y < lowest; y++) out.accept(new BlockPos(x, y, z), earth);
					if (ground < lowest) out.accept(new BlockPos(x, lowest, z), turf);
					continue;
				}
				boolean walled = drawing.get(plot.ownX(east, south), 0, plot.ownZ(east, south)) != null;
				for (int y = ground; y < floor; y++) out.accept(new BlockPos(x, y, z), walled ? base : earth);
				if (!walled) out.accept(new BlockPos(x, floor, z), turf);
				for (int y = floor + 1; y <= Math.max(top, ground) + HEADROOM; y++) out.accept(new BlockPos(x, y, z), AIR);
			}
		}
	}
}
