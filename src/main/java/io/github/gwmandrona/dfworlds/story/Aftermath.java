package io.github.gwmandrona.dfworlds.story;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Wears down or repairs a town that already stands. A building changes only if every block of it is still as the mod
 * built it, so whatever a player built or altered stays. Containers are never touched.
 */
final class Aftermath {
	/** No drops, and no neighbours falling off before their own turn. */
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private Aftermath() {}

	static void show(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, SiteFate.Kind before, SiteFate.Kind now) {
		Palette palette = Palette.of(story, place);
		for (StoryLevel.PlacedPlot placed : story.plotsOf(place.site().id())) {
			// Rooms in the rock are carved in another way, and do not show their fate yet.
			if (StoryLevel.carved(place, placed.plot())) continue;
			Map<BlockPos, BlockState> built = blocks(placed, palette, before);
			if (!isUntouched(level, placed, built)) continue;
			blocks(placed, palette, now).forEach((pos, state) -> {
				if (!level.getBlockState(pos).equals(state) && !(level.getBlockEntity(pos) instanceof Container)) level.setBlock(pos, state, QUIETLY);
			});
		}
	}

	private static Map<BlockPos, BlockState> blocks(StoryLevel.PlacedPlot placed, Palette palette, SiteFate.Kind fate) {
		Map<BlockPos, BlockState> blocks = new HashMap<>();
		TownPlacer.blocks(placed, palette, fate, (pos, state) -> {
			// The stair to the halls goes through a gate's floor.
			if (placed.plot().use() != TownPlan.Use.GATE || pos.getY() > placed.floorY()) blocks.put(pos, state);
		});
		return blocks;
	}

	private static boolean isUntouched(ServerLevel level, StoryLevel.PlacedPlot placed, Map<BlockPos, BlockState> built) {
		for (Map.Entry<BlockPos, BlockState> block : built.entrySet()) {
			BlockState actual = level.getBlockState(block.getKey());
			// Doors open and close, so only the kind of block counts.
			if (actual.is(block.getValue().getBlock())) continue;
			boolean nature = block.getValue().isAir() && actual.canBeReplaced();
			if (!nature && !(actual.is(Blocks.CHEST) && isHoard(placed, block.getKey()))) return false;
		}
		return true;
	}

	/** Where {@link Stores} and {@link Inhabitants} put the chests of a ruin. */
	private static boolean isHoard(StoryLevel.PlacedPlot placed, BlockPos pos) {
		return pos.equals(placed.at(1, 1, -1)) || pos.equals(placed.at(-1, 1, -1));
	}
}
