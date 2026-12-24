package io.github.gwmandrona.dfworlds.underworld;

import io.github.gwmandrona.dfworlds.terrain.UnderworldTerrain;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** The hall of the demon who waits near an opened shaft: black walls without a roof, and a throne with a hoard behind it. */
final class Keep {
	static final int RADIUS = 12;
	private static final int WALL = 8;
	private static final int TOWER = 13;
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private Keep() {
	}

	/** The middle of the hall's floor: the most even ground some way off, so a newcomer has time to look around. */
	static BlockPos site(UnderworldTerrain terrain, Shaft shaft) {
		BlockPos best = null;
		double least = Double.MAX_VALUE;
		for (int step = 0; step < 48; step++) {
			double angle = step % 16 * Math.PI / 8;
			int distance = 60 + step / 16 * 12;
			int x = shaft.x() + (int) Math.round(Math.cos(angle) * distance);
			int z = shaft.z() + (int) Math.round(Math.sin(angle) * distance);
			int[] heights = new int[25];
			int bad = 0;
			for (int i = 0; i < 25; i++) {
				int px = x + (i % 5 - 2) * RADIUS / 2;
				int pz = z + (i / 5 - 2) * RADIUS / 2;
				heights[i] = terrain.floor(px, pz);
				bad += terrain.isSolidGround(px, pz) ? 0 : 1;
			}
			Arrays.sort(heights);
			double score = heights[24] - heights[0] + bad * 8;
			if (score < least) {
				least = score;
				best = new BlockPos(x, heights[14], z);
			}
		}
		return best;
	}

	/** The gate faces the shaft. */
	static void build(ServerLevel level, BlockPos middle, UnderworldTerrain terrain, Shaft shaft) {
		Direction front = front(middle, shaft);
		Direction right = front.getClockWise();
		for (int f = -RADIUS; f <= RADIUS; f++) {
			for (int r = -RADIUS; r <= RADIUS; r++) {
				column(level, middle.relative(front, f).relative(right, r), f, r, terrain);
			}
		}
		// A step out of the gate, whatever the ground is like there.
		for (int f = RADIUS + 1; f <= RADIUS + 6; f++) {
			for (int r = -2; r <= 2; r++) {
				BlockPos step = middle.relative(front, f).relative(right, r);
				int ground = Math.clamp(terrain.floor(step.getX(), step.getZ()), middle.getY() - (f - RADIUS), middle.getY() + (f - RADIUS));
				for (int y = Math.min(ground, terrain.floor(step.getX(), step.getZ())); y <= ground + 4; y++) {
					level.setBlock(step.atY(y), y <= ground ? Blocks.BLACKSTONE.defaultBlockState() : Blocks.AIR.defaultBlockState(), QUIET);
				}
			}
		}
		BlockPos seat = middle.relative(front, -8);
		for (int r = -2; r <= 2; r++) {
			for (int f = -1; f <= 1; f++) {
				level.setBlock(seat.relative(right, r).relative(front, f).above(), Blocks.POLISHED_BLACKSTONE.defaultBlockState(), QUIET);
			}
		}
		for (int r = -1; r <= 1; r++) {
			level.setBlock(seat.above(2).relative(right, r), Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, front.getOpposite()), QUIET);
			for (int y = 2; y <= (r == 0 ? 6 : 5); y++) {
				level.setBlock(seat.above(y).relative(right, r).relative(front, -1), Blocks.CRYING_OBSIDIAN.defaultBlockState(), QUIET);
			}
		}
	}

	private static void column(ServerLevel level, BlockPos at, int f, int r, UnderworldTerrain terrain) {
		int floor = at.getY();
		int edge = Math.max(Math.abs(f), Math.abs(r));
		boolean tower = Math.abs(f) >= RADIUS - 2 && Math.abs(r) >= RADIUS - 2;
		boolean gate = f == RADIUS && Math.abs(r) <= 2;
		boolean pillar = !tower && Math.abs(r) == 6 && f % 5 == 0;
		int ground = terrain.floor(at.getX(), at.getZ());
		for (int y = Math.min(ground, floor); y < floor; y++) {
			level.setBlock(at.atY(y), Blocks.BLACKSTONE.defaultBlockState(), QUIET);
		}
		int height = tower ? TOWER : edge == RADIUS ? WALL + ((f + r) % 2 == 0 ? 1 : 0) : pillar ? 6 : 0;
		int clear = Math.max(floor + TOWER + 2, ground + 1);
		BlockState bricks = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
		level.setBlock(at, edge < RADIUS && Math.abs(r) <= 1 ? Blocks.CRIMSON_PLANKS.defaultBlockState() : bricks, QUIET);
		for (int y = 1; floor + y <= clear; y++) {
			BlockState state = y > height || gate && y <= 6 ? Blocks.AIR.defaultBlockState()
				: (at.getX() * 31 + y * 17 + at.getZ() * 13) % 9 == 0 ? Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS.defaultBlockState() : bricks;
			if (pillar && y == height + 1 || tower && Math.abs(f) == RADIUS - 1 && Math.abs(r) == RADIUS - 1 && y == height + 1) {
				state = Blocks.SOUL_CAMPFIRE.defaultBlockState();
			}
			level.setBlock(at.atY(floor + y), state, QUIET);
		}
	}

	/** Where the demon sits, in front of the throne. */
	static BlockPos stand(BlockPos middle, Shaft shaft) {
		return middle.relative(front(middle, shaft), -4).above();
	}

	/** Behind the throne. */
	static BlockPos chest(BlockPos middle, Shaft shaft) {
		return middle.relative(front(middle, shaft), -10).above();
	}

	private static Direction front(BlockPos middle, Shaft shaft) {
		return Direction.getApproximateNearest(shaft.x() - middle.getX(), 0, shaft.z() - middle.getZ());
	}

	/** What it has gathered, in a chest. */
	static void hoard(ServerLevel level, BlockPos middle, Shaft shaft) {
		BlockPos chest = chest(middle, shaft);
		level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, front(middle, shaft).getClockWise()));
		if (!(level.getBlockEntity(chest) instanceof Container container)) {
			return;
		}
		RandomSource random = level.getRandom();
		List<ItemStack> goods = List.of(stack(Items.NETHERITE_SCRAP, 6 + random.nextInt(5)), stack(Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE, 2),
			stack(Items.GOLD_INGOT, 12 + random.nextInt(20)), stack(Items.DIAMOND, 5 + random.nextInt(6)), stack(Items.GOLDEN_APPLE, 2 + random.nextInt(2)),
			stack(Items.EXPERIENCE_BOTTLE, 12 + random.nextInt(12)));
		for (ItemStack goodsStack : goods) {
			int slot = random.nextInt(container.getContainerSize());
			while (!container.getItem(slot).isEmpty()) {
				slot = (slot + 1) % container.getContainerSize();
			}
			container.setItem(slot, goodsStack);
		}
		container.setChanged();
	}

	private static ItemStack stack(Item item, int count) {
		return new ItemStack(item, count);
	}
}
