package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.building.Brick;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Stuff;
import java.util.Set;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Cuts or builds a few steps before every door, because on a slope the ground there can be higher or lower than the floor. */
final class Doorsteps {
	/** How far from the wall they reach. */
	static final int REACH = 3;
	private static final int HEADROOM = 3;
	private static final Set<TownPlan.Use> WITHOUT_DOOR = Set.of(TownPlan.Use.DEN, TownPlan.Use.TENT, TownPlan.Use.FIRE);

	private Doorsteps() {}

	/** Every block to change, from the ground as it was generated. */
	static void blocks(StoryLevel story, StoryLevel.PlacedPlot placed, BiConsumer<BlockPos, BlockState> out) {
		if (WITHOUT_DOOR.contains(placed.plot().use()) || StoryLevel.isCarved(placed)) return;
		blocks(story, placed, 1, out);
	}

	/** A tent is open at both ends, and too low to jump in. */
	static void blocksAtTent(StoryLevel story, StoryLevel.PlacedPlot placed, BiConsumer<BlockPos, BlockState> out) {
		blocks(story, placed, 1, out);
		blocks(story, placed, -1, out);
	}

	/** @param south 1 for the south side, -1 for the north side */
	private static void blocks(StoryLevel story, StoryLevel.PlacedPlot placed, int south, BiConsumer<BlockPos, BlockState> out) {
		Look look = placed.plot().look();
		BlockState step = look != null ? Masonry.state(look, Brick.of(Stuff.BASE)) : Palette.of(story, placed.place()).foundation().defaultBlockState();
		for (int away = 1; away <= REACH; away++) {
			for (int side = -1; side <= 1; side++) {
				BlockPos floor = placed.at(side, 0, south * (placed.plot().depth() / 2 + away));
				if (look == null ? story.isBuilt(floor.above()) : story.isOnPlot(floor.getX(), floor.getZ())) continue;
				int ground = story.dry().at(floor.getX(), floor.getZ());
				// One block up or down for each block away from the door.
				int highest = floor.getY() + away - 1, lowest = floor.getY() - away;
				if (ground > highest) {
					for (int y = highest + 1; y <= Math.max(ground, highest + HEADROOM); y++) {
						// The roof over the door stays, however steep the slope is.
						if (y <= floor.getY() + HEADROOM || !story.isDrawn(floor.atY(y))) out.accept(floor.atY(y), Blocks.AIR.defaultBlockState());
					}
					out.accept(floor.atY(highest), step);
				}
				for (int y = ground + 1; y <= lowest; y++) out.accept(floor.atY(y), step);
			}
		}
	}

	/** The same in a town that was generated without steps. Only touches what nature put there. */
	static void repair(ServerLevel level, StoryLevel story, StoryLevel.PlacedPlot placed) {
		blocks(story, placed, (pos, state) -> {
			// Whatever a neighbor needs, the land of a player stays as it is.
			if (Property.isOwned(level, pos)) return;
			BlockState now = level.getBlockState(pos);
			if (!now.equals(state) && (isNatural(now) || now.isAir() && !state.isAir())) level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
		});
	}

	static boolean isNatural(BlockState state) {
		return !state.isAir() && (state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.TERRACOTTA)
			|| state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.GRAVEL) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.SNOW_BLOCK) || state.is(BlockTags.FLOWERS)
			|| state.canBeReplaced() && state.getFluidState().isEmpty());
	}
}
