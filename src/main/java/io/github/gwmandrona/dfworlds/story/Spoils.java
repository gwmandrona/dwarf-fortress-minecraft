package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.model.Entity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What an army leaves in the streets: broken goods after a plunder, and the banners of whoever conquered the town. It only
 * goes where there is nothing yet, and only what is still as the mod put it is taken away.
 */
final class Spoils {
	/** Poles and fires stand this far from the middle of the square, clear of the streets. */
	private static final int CORNER = 4;
	private static final int POLE = 3;
	/** Neither black, which is for goblins, nor white, which would be a sign of peace. */
	private static final List<DyeColor> COLORS = List.of(DyeColor.RED, DyeColor.BLUE, DyeColor.YELLOW, DyeColor.PURPLE, DyeColor.ORANGE, DyeColor.CYAN);
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private Spoils() {}

	/** @param conqueror the civilization whose banners hang here, or -1 */
	static void show(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, boolean plundered, int conqueror) {
		blocks(story, place, plundered, conqueror).forEach((pos, state) -> {
			boolean onWall = state.getBlock() instanceof WallBannerBlock;
			BlockPos support = onWall ? pos.relative(state.getValue(WallBannerBlock.FACING).getOpposite()) : pos.below();
			BlockState there = level.getBlockState(pos);
			// Snow and grass do not matter.
			if (there.canBeReplaced() && there.getFluidState().isEmpty() && level.getBlockState(support).isSolid()) level.setBlock(pos, state, QUIETLY);
		});
	}

	/** Takes away what {@link #show} put here for the same arguments. */
	static void clear(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, boolean plundered, int conqueror) {
		// From the top down, so that nothing falls.
		List<Map.Entry<BlockPos, BlockState>> blocks = new ArrayList<>(blocks(story, place, plundered, conqueror).entrySet());
		for (Map.Entry<BlockPos, BlockState> block : blocks.reversed()) {
			if (level.getBlockState(block.getKey()).is(block.getValue().getBlock())) level.setBlock(block.getKey(), Blocks.AIR.defaultBlockState(), QUIETLY);
		}
	}

	/** In the order they have to be placed in. */
	private static Map<BlockPos, BlockState> blocks(StoryLevel story, StoryLevel.PlacedSite place, boolean plundered, int conqueror) {
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		if (conqueror >= 0) banners(story, place, colorOf(story, conqueror), blocks);
		if (plundered) litter(story, place, blocks);
		return blocks;
	}

	private static void banners(StoryLevel story, StoryLevel.PlacedSite place, DyeColor color, Map<BlockPos, BlockState> out) {
		boolean deep = place.plan().underground();
		int away = deep ? CORNER + 1 : CORNER;
		for (int x = -away; x <= away; x += 2 * away) {
			for (int z = -away; z <= away; z += 2 * away) {
				BlockPos foot = ground(story, place, x, z);
				for (int y = 0; y < POLE - 1; y++) out.put(foot.above(y), Blocks.DARK_OAK_LOG.defaultBlockState());
				out.put(foot.above(POLE - 1), Blocks.BANNER.pick(color).defaultBlockState());
			}
		}
		// The garrison's fire.
		if (!deep) out.put(ground(story, place, CORNER, 0), Blocks.CAMPFIRE.defaultBlockState());
		for (StoryLevel.PlacedPlot placed : story.plotsOf(place.site().id())) {
			if (story.isOwned(placed)) continue;
			TownPlan.Plot plot = placed.plot();
			// They take the best houses in town, and some of the others.
			if (plot.use() == TownPlan.Use.HOME && Math.floorMod(plot.x() * 7 + plot.z(), 3) != 0) continue;
			// On both sides of the door, because a banner hangs down two blocks.
			for (int side = -1; side <= 1; side += 2) {
				out.put(placed.at(side, 3, plot.depth() / 2 + 1), placed.turn(Blocks.WALL_BANNER.pick(color).defaultBlockState().setValue(WallBannerBlock.FACING, Direction.SOUTH)));
			}
		}
	}

	private static void litter(StoryLevel story, StoryLevel.PlacedSite place, Map<BlockPos, BlockState> out) {
		BlockState[] things = {Blocks.HAY_BLOCK.defaultBlockState(), Blocks.OAK_SLAB.defaultBlockState(), Blocks.COBWEB.defaultBlockState(),
			Palette.of(story, place).rubble().defaultBlockState(), Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false)};
		for (StoryLevel.PlacedPlot placed : story.plotsOf(place.site().id())) {
			if (story.isOwned(placed)) continue;
			TownPlan.Plot plot = placed.plot();
			int luck = Math.floorMod(plot.x() * 31 + plot.z() * 17, 97);
			for (int side = -1; side <= 1; side += 2) {
				// Beside the door, never in the way of it.
				if ((luck + side) % 4 == 0) continue;
				int dx = side * (2 + luck % 2), dz = plot.depth() / 2 + 2, x = plot.x() + plot.turnX(dx, dz), z = plot.z() + plot.turnZ(dx, dz);
				out.putIfAbsent(ground(story, place, x, z), things[Math.floorMod(luck + side, things.length)]);
			}
		}
	}

	/** The first block above the ground or, in the rock, above the floor of the halls. */
	static BlockPos ground(StoryLevel story, StoryLevel.PlacedSite place, int dx, int dz) {
		int x = place.centerX() + dx, z = place.centerZ() + dz;
		return new BlockPos(x, 1 + (place.plan().underground() ? place.hallY() : story.dry().at(x, z)), z);
	}

	static DyeColor colorOf(StoryLevel story, int civilization) {
		String race = story.history().entity(civilization).map(Entity::race).orElse("").toUpperCase(Locale.ROOT);
		return race.equals("GOBLIN") ? DyeColor.BLACK : COLORS.get(Math.floorMod(civilization, COLORS.size()));
	}
}
