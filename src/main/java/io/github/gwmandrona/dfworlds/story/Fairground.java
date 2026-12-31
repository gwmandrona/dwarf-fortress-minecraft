package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.season.Act;
import io.github.gwmandrona.dfworlds.season.Festival;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * What a festival puts into the square: a pole to dance around, garlands of lanterns, tables with cakes and
 * benches, booths with striped awnings, something of the season and
 * targets to throw at. Like {@link Stalls}, it only goes where there is nothing but plants, and only what it put there is
 * taken away. The plants come back.
 */
final class Fairground {
	/** Dancers go around the pole this far from it. */
	static final int RING = 3;
	/** From where to throw, in blocks from the targets. */
	static final int THROW = 8;
	private static final int POLE = 8, FENCE = 3;
	/** The garlands hang this high, above all heads. */
	private static final int GARLAND = 5;
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private Fairground() {}

	/** How far from the middle the tables stand. Halls in the rock are narrower than a square. */
	private static int edge(StoryLevel.PlacedSite place) { return place.plan().underground() ? 5 : 7; }

	static FestivalData.Fair show(ServerLevel level, StoryLevel story, StoryLevel.PlacedSite place, Festival festival) {
		List<FestivalData.Placed> placed = new ArrayList<>();
		blocks(story, place, festival).forEach((pos, state) -> put(level, placed, pos, state));
		for (Map<BlockPos, BlockState> booth : booths(story, place, festival)) {
			// Half a booth is none.
			int floor = booth.keySet().stream().mapToInt(BlockPos::getY).min().orElseThrow();
			if (booth.keySet().stream().allMatch(p -> level.getBlockState(p).isAir() && level.getBlockState(p.atY(floor - 1)).isSolid())) booth.forEach((pos, state) -> put(level, placed, pos, state));
		}
		return new FestivalData.Fair(festival.key(), placed);
	}

	/** Puts it there if there is room, and something that carries it. */
	private static void put(ServerLevel level, List<FestivalData.Placed> placed, BlockPos pos, BlockState state) {
		BlockState there = level.getBlockState(pos), below = level.getBlockState(pos.below());
		boolean stands = below.isSolid() || placed.stream().anyMatch(p -> !p.before() && isHeld(state, pos, p));
		boolean plant = there.getBlock() instanceof VegetationBlock && there.getCollisionShape(level, pos).isEmpty();
		if (!plant && !there.canBeReplaced() || !there.getFluidState().isEmpty() || !stands) return;
		// Grass dies under a table, and should be there again later. So should the flowers.
		if (below.is(Blocks.GRASS_BLOCK)) placed.add(new FestivalData.Placed(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), true));
		if (plant) {
			if (there.getBlock() instanceof DoublePlantBlock) {
				BlockPos other = there.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
				if (level.getBlockState(other).is(there.getBlock())) {
					placed.add(new FestivalData.Placed(other, level.getBlockState(other), true));
					level.setBlock(other, Blocks.AIR.defaultBlockState(), QUIETLY);
				}
			}
			placed.add(new FestivalData.Placed(pos, there, true));
		}
		level.setBlock(pos, state, QUIETLY);
		placed.add(new FestivalData.Placed(pos, state, false));
	}

	/** What stands needs something below it, what hangs needs something above it, and garlands and cloth go from one to the next. */
	private static boolean isHeld(BlockState state, BlockPos pos, FestivalData.Placed by) {
		if (by.pos().equals(pos.below())) return true;
		if (state.getValueOrElse(BlockStateProperties.HANGING, false)) return by.pos().equals(pos.above());
		if (state.getBlock() instanceof WallBannerBlock) return by.pos().equals(pos.relative(state.getValue(WallBannerBlock.FACING).getOpposite()));
		return (state.is(Blocks.IRON_CHAIN) || state.is(BlockTags.WOOL) || state.is(BlockTags.LEAVES)) && by.pos().distManhattan(pos) == 1;
	}

	static void clear(ServerLevel level, FestivalData.Fair fair) {
		// From the top down, so that nothing falls.
		for (FestivalData.Placed block : fair.blocks().reversed()) {
			if (block.before()) {
				BlockState there = level.getBlockState(block.pos());
				if (block.state().is(Blocks.GRASS_BLOCK) ? there.is(Blocks.DIRT) : there.isAir()) level.setBlock(block.pos(), block.state(), QUIETLY);
			} else if (level.getBlockState(block.pos()).is(block.state().getBlock()) && !(level.getBlockEntity(block.pos()) instanceof Container c && !c.isEmpty())) {
				level.setBlock(block.pos(), Blocks.AIR.defaultBlockState(), QUIETLY);
			}
		}
	}

	/** In the order they have to be placed in. */
	private static Map<BlockPos, BlockState> blocks(StoryLevel story, StoryLevel.PlacedSite place, Festival festival) {
		Map<BlockPos, BlockState> out = new LinkedHashMap<>();
		DyeColor color = Spoils.colorOf(story, place.site().ownerId());
		BlockPos foot = Spoils.ground(story, place, 0, 0);
		BlockState lantern = (festival.has(Act.CEREMONY) ? Blocks.SOUL_LANTERN : Blocks.LANTERN).defaultBlockState();
		for (int y = 0; y < POLE; y++) out.put(foot.above(y), Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
		out.put(foot.above(POLE), Blocks.BANNER.pick(color).defaultBlockState());
		for (Direction side : Direction.Plane.HORIZONTAL) {
			// A wreath with the colors of the town below it.
			out.put(foot.above(POLE - 1).relative(side), (place.plan().underground() ? Blocks.MOSS_BLOCK : Blocks.FLOWERING_AZALEA_LEAVES).defaultBlockState()
				.trySetValue(LeavesBlock.PERSISTENT, true));
			out.put(foot.above(POLE - 2).relative(side), Blocks.WALL_BANNER.pick(side.getAxis() == Direction.Axis.X ? color : DyeColor.WHITE).defaultBlockState().setValue(WallBannerBlock.FACING, side));
		}

		int edge = edge(place);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockState chain = Blocks.IRON_CHAIN.defaultBlockState().setValue(ChainBlock.AXIS, side.getAxis());
			for (int away = 1; away < edge - 1; away++) {
				BlockPos at = foot.above(GARLAND).relative(side, away);
				out.put(at, chain);
				if (away % 3 == 2) out.put(at.below(), lantern.setValue(LanternBlock.HANGING, true));
			}
			BlockPos post = Spoils.ground(story, place, side.getStepX() * (edge - 1), side.getStepZ() * (edge - 1));
			for (BlockPos at = post; at.getY() <= foot.getY() + GARLAND; at = at.above()) out.put(at, Blocks.SPRUCE_FENCE.defaultBlockState());
		}
		for (int side = -2; side <= 2; side++) {
			table(out, Spoils.ground(story, place, side, edge), side, color);
			table(out, Spoils.ground(story, place, edge, side), side, color);
			if (side == 0) continue;
			out.put(Spoils.ground(story, place, side, edge + 1), bench(Direction.SOUTH));
			out.put(Spoils.ground(story, place, edge + 1, side), bench(Direction.EAST));
		}
		for (int[] at : new int[][] {{edge, 3}, {edge, -3}, {-3, edge}, {3, edge}, {-edge, 3}, {-edge, -3}}) {
			BlockPos lamp = Spoils.ground(story, place, at[0], at[1]);
			for (int y = 0; y < FENCE; y++) out.put(lamp.above(y), Blocks.SPRUCE_FENCE.defaultBlockState());
			out.put(lamp.above(FENCE), lantern);
		}
		// The rock knows no seasons.
		if (!place.plan().underground()) decorate(out, story, place, festival);
		if (festival.has(Act.THROWING)) {
			for (BlockPos target : targets(story, place)) {
				out.put(target.below(), Blocks.HAY_BLOCK.defaultBlockState());
				out.put(target, Blocks.TARGET.defaultBlockState());
			}
		}
		return out;
	}

	private static void table(Map<BlockPos, BlockState> out, BlockPos pos, int side, DyeColor color) {
		out.put(pos, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
		out.put(pos.above(), side % 2 == 0 ? Blocks.CAKE.defaultBlockState()
			: Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 2 + Math.floorMod(side, 2)).setValue(CandleBlock.LIT, true));
	}

	private static BlockState bench(Direction back) { return Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, back); }

	/** Three booths in the corners of the square, each with something else to sell. Halls in the rock have no room for them. */
	private static List<Map<BlockPos, BlockState>> booths(StoryLevel story, StoryLevel.PlacedSite place, Festival festival) {
		if (place.plan().underground()) return List.of();
		DyeColor color = Spoils.colorOf(story, place.site().ownerId());
		BlockState[][] wares = {
			{Blocks.CAKE.defaultBlockState(), Blocks.PUMPKIN.defaultBlockState(), Blocks.MELON.defaultBlockState()},
			{Blocks.POTTED_POPPY.defaultBlockState(), Blocks.POTTED_CORNFLOWER.defaultBlockState(), Blocks.POTTED_AZALEA.defaultBlockState()},
			{Blocks.LANTERN.defaultBlockState(), Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 3).setValue(CandleBlock.LIT, true), Blocks.LANTERN.defaultBlockState()}
		};
		int[][] corners = {{5, -5}, {-5, -5}, {-5, 5}};
		List<Map<BlockPos, BlockState>> booths = new ArrayList<>();
		for (int i = 0; i < corners.length; i++) {
			booths.add(booth(Spoils.ground(story, place, corners[i][0], corners[i][1]), corners[i][1] < 0 ? Direction.SOUTH : Direction.NORTH, i == 1 ? DyeColor.YELLOW : color,
				wares[Math.floorMod(i + festival.season().ordinal(), wares.length)]));
		}
		return booths;
	}

	/** A counter with wares under a striped awning that slopes towards the square. */
	private static Map<BlockPos, BlockState> booth(BlockPos middle, Direction front, DyeColor color, BlockState[] wares) {
		Map<BlockPos, BlockState> out = new LinkedHashMap<>();
		Direction aside = front.getClockWise();
		for (int off = -1; off <= 1; off++) {
			BlockPos before = middle.relative(aside, off).relative(front), behind = middle.relative(aside, off).relative(front, -1);
			BlockState cloth = Blocks.WOOL.pick(off == 0 ? DyeColor.WHITE : color).defaultBlockState();
			out.put(before, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, front.getOpposite()).setValue(StairBlock.HALF, Half.TOP));
			out.put(before.above(), wares[off + 1]);
			if (off != 0) for (int y = 0; y < 3; y++) out.put(behind.above(y), Blocks.SPRUCE_FENCE.defaultBlockState());
			out.put(behind.above(3), cloth);
			out.put(middle.relative(aside, off).above(3), cloth);
			out.put(before.above(2), cloth);
		}
		out.put(middle.relative(front, -1), Blocks.HAY_BLOCK.defaultBlockState());
		return out;
	}

	private static void decorate(Map<BlockPos, BlockState> out, StoryLevel story, StoryLevel.PlacedSite place, Festival festival) {
		BlockPos[] at = new BlockPos[5];
		for (int i = 0; i < at.length; i++) at[i] = Spoils.ground(story, place, i - 2, -7);
		switch (festival.season()) {
			case SPRING -> {
				out.put(at[0], Blocks.FLOWERING_AZALEA.defaultBlockState());
				out.put(at[1], Blocks.POTTED_OXEYE_DAISY.defaultBlockState());
				out.put(at[2], Blocks.FLOWERING_AZALEA.defaultBlockState());
				out.put(at[3], Blocks.POTTED_ALLIUM.defaultBlockState());
				out.put(at[4], Blocks.FLOWERING_AZALEA.defaultBlockState());
			}
			case SUMMER -> {
				out.put(at[0], Blocks.HAY_BLOCK.defaultBlockState());
				out.put(at[0].above(), Blocks.POTTED_POPPY.defaultBlockState());
				out.put(at[1], Blocks.MELON.defaultBlockState());
				out.put(at[3], Blocks.MELON.defaultBlockState());
				out.put(at[4], Blocks.HAY_BLOCK.defaultBlockState());
				out.put(at[4].above(), Blocks.POTTED_POPPY.defaultBlockState());
			}
			case AUTUMN -> {
				out.put(at[0], Blocks.HAY_BLOCK.defaultBlockState());
				out.put(at[0].above(), Blocks.JACK_O_LANTERN.defaultBlockState());
				out.put(at[1], Blocks.PUMPKIN.defaultBlockState());
				out.put(at[2], Blocks.HAY_BLOCK.defaultBlockState());
				out.put(at[2].above(), Blocks.PUMPKIN.defaultBlockState());
				out.put(at[3], Blocks.HAY_BLOCK.defaultBlockState());
				out.put(at[4], Blocks.JACK_O_LANTERN.defaultBlockState());
			}
			case WINTER -> {
				// A tree hung with lights.
				BlockState needles = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
				out.put(at[2], Blocks.SPRUCE_LOG.defaultBlockState());
				for (int side : new int[] {1, 3}) {
					out.put(at[side], needles);
					out.put(at[side].above(), Blocks.LANTERN.defaultBlockState());
				}
				out.put(at[2].above(), needles);
				out.put(at[2].above(2), needles);
				out.put(at[2].above(3), Blocks.LANTERN.defaultBlockState());
			}
		}
	}

	/** Out along the western street, in a corner of the square, or at the end of the hall. */
	static List<BlockPos> targets(StoryLevel story, StoryLevel.PlacedSite place) {
		List<BlockPos> all = new ArrayList<>();
		for (int side = -1; side <= 1; side++) {
			all.add((place.plan().underground() ? Spoils.ground(story, place, side * 3, -5) : place.plan().ways() != null ? Spoils.ground(story, place, 1 - Ways.SQUARE, -7 + side * 2) : Spoils.ground(story, place, -17, -8 + side * 2)).above());
		}
		return all;
	}
}
