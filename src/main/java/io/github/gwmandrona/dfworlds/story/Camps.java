package io.github.gwmandrona.dfworlds.story;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RotationSegment;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The fires and tents that armies put up for a rest. They stand on open ground only, and once the army is gone and nobody
 * looks, whatever is still as the mod put it is taken away.
 */
final class Camps {
	/** How far the tents stand from the fire. */
	private static final int AROUND = 8;
	/** Where else a large tent may stand if the ground there is not level: to the side, and further out. */
	private static final int[][] ELSEWHERE = {{0, 0}, {0, 2}, {2, 0}, {-2, 0}, {4, 1}, {-4, 1}, {0, 4}};
	/** Nobody sees a camp vanish from this far away. */
	private static final int UNSEEN = 64;
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

	private Camps() {}

	/** Puts up what fits around this block. Gives the place of the fire, or of its missing. */
	static BlockPos pitch(ServerLevel level, StoryLevel story, ArmyData data, ArmyData.Army army, BlockPos middle) {
		DyeColor color = Spoils.colorOf(story, army.orders.civ());
		put(level, data, army, Map.of(middle, Blocks.CAMPFIRE.defaultBlockState()));
		for (Direction side : Direction.Plane.HORIZONTAL) {
			seat(level, data, army, middle, side);
			BlockPos foot = ground(level, middle.relative(side, AROUND));
			boolean general = side == Direction.from2DDataValue(Math.floorMod(army.id, 4));
			boolean stands = false;
			for (int i = 0; i < ELSEWHERE.length && !stands; i++) {
				BlockPos at = ground(level, middle.relative(side, AROUND + ELSEWHERE[i][1]).relative(side.getClockWise(), ELSEWHERE[i][0]));
				stands = put(level, data, army, general ? pavilion(at, side, color) : longTent(at, side, color));
			}
			if (!stands) put(level, data, army, general ? Map.of(foot, Blocks.BANNER.pick(color).defaultBlockState()) : tent(foot, side, color));
		}
		return middle;
	}

	/** A log beside the fire, and what is left of the firewood. */
	private static void seat(ServerLevel level, ArmyData data, ArmyData.Army army, BlockPos middle, Direction side) {
		Direction aside = side.getClockWise();
		BlockState log = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, aside.getAxis());
		BlockPos at = ground(level, middle.relative(side, 3));
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		blocks.put(at, log);
		blocks.put(at.relative(aside), log);
		if (put(level, data, army, blocks) && side.getAxis() == Direction.Axis.X) {
			BlockPos pile = ground(level, middle.relative(side, 4).relative(aside, 4));
			Map<BlockPos, BlockState> stores = new LinkedHashMap<>();
			stores.put(pile, Blocks.HAY_BLOCK.defaultBlockState());
			stores.put(pile.relative(aside), Blocks.SPRUCE_FENCE.defaultBlockState());
			stores.put(pile.above(), Blocks.LANTERN.defaultBlockState());
			put(level, data, army, stores);
		}
	}

	/** Two walls that lean against each other, open towards the fire. For where there is no room for more. */
	private static Map<BlockPos, BlockState> tent(BlockPos foot, Direction out, DyeColor color) {
		BlockState cloth = Blocks.WOOL.pick(color).defaultBlockState(), plain = Blocks.WOOL.pick(DyeColor.WHITE).defaultBlockState();
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		Direction aside = out.getClockWise();
		for (int depth = 0; depth < 3; depth++) {
			BlockPos row = foot.relative(out, depth);
			for (int end = -1; end <= 1; end += 2) {
				blocks.put(row.relative(aside, 2 * end), plain);
				blocks.put(row.relative(aside, end).above(), plain);
			}
			blocks.put(row.above(2), cloth);
		}
		return blocks;
	}

	/** Room for six on their bedrolls, with a pole in front, striped canvas, and a lantern under the ridge. */
	static Map<BlockPos, BlockState> longTent(BlockPos foot, Direction out, DyeColor color) {
		BlockState cloth = Blocks.WOOL.pick(color).defaultBlockState(), plain = Blocks.WOOL.pick(DyeColor.WHITE).defaultBlockState();
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		Direction aside = out.getClockWise();
		int last = 5;
		for (int depth = 0; depth <= last; depth++) {
			BlockPos row = foot.relative(out, depth);
			BlockState canvas = depth == 0 || depth == last ? cloth : plain;
			for (int end = -1; end <= 1; end += 2) {
				for (int off = 3; off > 0; off--) blocks.put(row.relative(aside, end * off).above(3 - off), canvas);
				if (depth == last) {
					// The back is closed.
					for (int y = 0; y < 2; y++) blocks.put(row.relative(aside, end).above(y), plain);
					blocks.put(row.relative(aside, 2 * end), plain);
				} else if (depth > 0) {
					blocks.put(row.relative(aside, 2 * end), Blocks.CARPET.pick(depth % 2 == 0 ? color : DyeColor.BROWN).defaultBlockState());
				}
			}
			blocks.put(row.above(3), cloth);
			if (depth == last) for (int y = 0; y < 3; y++) blocks.put(row.above(y), plain);
		}
		blocks.put(foot.relative(out, 2).above(2), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		blocks.put(foot.relative(out, last - 1), Blocks.HAY_BLOCK.defaultBlockState());
		return blocks;
	}

	/** Where the general sleeps: posts, hangings in two colors, a pointed roof and a banner on either side of the way in. */
	static Map<BlockPos, BlockState> pavilion(BlockPos foot, Direction out, DyeColor color) {
		BlockState cloth = Blocks.WOOL.pick(color).defaultBlockState(), plain = Blocks.WOOL.pick(DyeColor.WHITE).defaultBlockState();
		BlockState post = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
		Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
		Direction aside = out.getClockWise();
		for (int y = 0; y < 3; y++) {
			for (int depth = 0; depth < 5; depth++) {
				for (int off = -2; off <= 2; off++) {
					boolean endX = Math.abs(off) == 2, endZ = depth == 0 || depth == 4;
					if (!endX && !endZ || off == 0 && depth == 0 && y < 2) continue;
					blocks.put(foot.relative(out, depth).relative(aside, off).above(y), endX && endZ ? post : (off + depth) % 2 == 0 ? cloth : plain);
				}
			}
		}
		// Every ring of the roof is one block higher and further in.
		for (int ring = 3; ring >= 0; ring--) {
			for (int depth = -ring; depth <= ring; depth++) {
				for (int off = -ring; off <= ring; off++) {
					if (Math.max(Math.abs(depth), Math.abs(off)) != ring) continue;
					BlockPos at = foot.relative(out, 2 + depth).relative(aside, off).above(ring == 3 ? 2 : 5 - ring);
					// The lowest one only hangs over in stripes.
					if (ring == 3 && (depth + off & 1) != 0) continue;
					blocks.put(at, ring == 3 || ring == 1 ? cloth : plain);
				}
			}
		}
		BlockPos inside = foot.relative(out, 2);
		blocks.put(inside.above(4), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		for (int depth = 1; depth <= 3; depth++) {
			for (int off = -1; off <= 1; off++) {
				BlockPos at = foot.relative(out, depth).relative(aside, off);
				// The general's map lies on the table at the back.
				if (depth == 3 && off == 0) blocks.put(at, Blocks.CARTOGRAPHY_TABLE.defaultBlockState());
				else blocks.put(at, Blocks.CARPET.pick(color).defaultBlockState());
			}
		}
		for (int end = -1; end <= 1; end += 2) blocks.put(foot.relative(out, -2).relative(aside, 2 * end), Blocks.BANNER.pick(color).defaultBlockState()
			.setValue(BannerBlock.ROTATION, RotationSegment.convertToSegment(out.getOpposite())));
		return blocks;
	}

	/** All of it, or nothing if the ground is not level and open there. */
	private static boolean put(ServerLevel level, ArmyData data, ArmyData.Army army, Map<BlockPos, BlockState> blocks) {
		int floor = blocks.keySet().stream().mapToInt(BlockPos::getY).min().orElseThrow();
		for (BlockPos pos : blocks.keySet()) {
			BlockState there = level.getBlockState(pos);
			if (!there.canBeReplaced() || !there.getFluidState().isEmpty()) return false;
			if (!Doorsteps.isNatural(level.getBlockState(new BlockPos(pos.getX(), floor - 1, pos.getZ())))) return false;
		}
		blocks.forEach((pos, state) -> {
			level.setBlock(pos, state, QUIETLY);
			data.tents.add(new ArmyData.Tent(army.id, pos.immutable(), level.getBlockState(pos)));
		});
		data.setDirty();
		return true;
	}

	private static BlockPos ground(ServerLevel level, BlockPos pos) {
		return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, pos);
	}

	/** Clears the camps of armies that have moved on. */
	static void clear(ServerLevel level, ArmyData data) {
		for (Iterator<ArmyData.Tent> all = data.tents.iterator(); all.hasNext();) {
			ArmyData.Tent tent = all.next();
			BlockPos pos = tent.pos();
			if (data.armies.stream().anyMatch(a -> a.id == tent.army() && !a.isMarching()) || !level.isLoaded(pos)
				|| level.getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), UNSEEN, false) != null) continue;
			// A fire may have burned out, but it is still the one that was put there.
			if (level.getBlockState(pos).is(tent.state().getBlock())) level.setBlock(pos, Blocks.AIR.defaultBlockState(), QUIETLY);
			all.remove();
			data.setDirty();
		}
	}
}
