package io.github.gwmandrona.dfworlds.underworld;

import io.github.gwmandrona.dfworlds.terrain.UnderworldTerrain;
import io.github.gwmandrona.dfworlds.smithing.Metals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The three by three shaft in the heart of a spire, and where it comes out below. A ladder leads all the way up, so
 * whoever falls in can climb back.
 *
 * @param x    the middle of the shaft, as is z
 * @param top  the highest open block above
 * @param lid  the highest layer that can seal it. Often that is above the open part, where only the hole that was dug is missing.
 * @param side the ladder is on the side of smaller z if this is -1, or larger z if it is 1
 */
record Shaft(int x, int z, int top, int lid, int side) {
	/** Below this, whoever falls down the shaft comes out in the underworld. */
	static final int EXIT = -252;
	/** Where they arrive in the underworld, and where someone climbing up leaves it. */
	static final int MOUTH = 121;
	/** Where a climber arrives above. */
	static final int RETURN = -250;
	private static final int BOTTOM = -256;
	/** From here down there is magma around the spire, not lava. */
	private static final int FOOT = -244;
	private static final int UNDERWORLD_TOP = UnderworldTerrain.HEIGHT - 2;
	private static final int LANDING = 5;
	private static final int QUIET = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	boolean contains(double blockX, double blockZ) {
		return blockX >= x - 1 && blockX < x + 2 && blockZ >= z - 1 && blockZ < z + 2;
	}

	/** The column with the ladder, at some height. */
	BlockPos ladder(int y) {
		return new BlockPos(x, y, z + side);
	}

	private BlockState rung() {
		return Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, side < 0 ? Direction.SOUTH : Direction.NORTH);
	}

	/**
	 * Hollows out the spire down to nothing.
	 *
	 * @param ledge a block that stays, so whoever dug here does not fall before they can look down
	 */
	void open(ServerLevel land, BlockPos ledge) {
		for (int y = top; y >= BOTTOM; y--) {
			// Walls first, or the lava of the magma sea would pour in.
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					if (Math.max(Math.abs(dx), Math.abs(dz)) == 2) {
						BlockPos pos = new BlockPos(x + dx, y, z + dz);
						boolean ladderWall = dx == 0 && dz == 2 * side;
						if (ladderWall || y < FOOT || !land.getFluidState(pos).isEmpty()) {
							wall(land, pos);
						}
					}
				}
			}
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					BlockPos pos = new BlockPos(x + dx, y, z + dz);
					if (!pos.equals(ledge)) {
						land.setBlock(pos, dx == 0 && dz == side ? rung() : Blocks.AIR.defaultBlockState(), QUIET);
					}
				}
			}
		}
	}

	private static void wall(ServerLevel level, BlockPos pos) {
		BlockState there = level.getBlockState(pos);
		if (!there.is(Blocks.OBSIDIAN) && !there.is(Blocks.ANCIENT_DEBRIS) && !there.is(Metals.ADAMANTINE_ORE)) {
			level.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), QUIET);
		}
	}

	/** Builds the other end: a hole in the roof, the spire's root with a ladder, and firm ground to land on. */
	void openBelow(ServerLevel underworld, UnderworldTerrain terrain) {
		int floor = floor(terrain);
		for (int dx = -LANDING; dx <= LANDING; dx++) {
			for (int dz = -LANDING; dz <= LANDING; dz++) {
				if (dx * dx + dz * dz > LANDING * LANDING + 1) {
					continue;
				}
				boolean shaft = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
				boolean root = Math.abs(dx) <= 1 && dz * side >= 2 && dz * side <= 4;
				for (int y = floor; y >= Math.min(floor, terrain.floor(x + dx, z + dz)); y--) {
					underworld.setBlock(new BlockPos(x + dx, y, z + dz), Blocks.BLACKSTONE.defaultBlockState(), QUIET);
				}
				int roof = shaft || root ? UNDERWORLD_TOP : terrain.ceiling(x + dx, z + dz) - 1;
				for (int y = floor + 1; y <= roof; y++) {
					BlockState state = root ? (y * 7 + dx * 3 + dz) % 11 == 0 ? Blocks.CRYING_OBSIDIAN.defaultBlockState() : Blocks.OBSIDIAN.defaultBlockState()
						: dx == 0 && dz == side ? rung() : Blocks.AIR.defaultBlockState();
					underworld.setBlock(new BlockPos(x + dx, y, z + dz), state, QUIET);
				}
			}
		}
	}

	/** The block to land on, above any pit. */
	int floor(UnderworldTerrain terrain) {
		return Math.max(30, terrain.floor(x, z));
	}

	/** A single full layer of rock that demons do not get through closes the way. */
	boolean isSealed(ServerLevel land) {
		for (int y = lid; y > EXIT; y--) {
			if (isFull(land, y)) {
				return true;
			}
		}
		return false;
	}

	private boolean isFull(ServerLevel land, int y) {
		for (BlockPos pos : BlockPos.betweenClosed(x - 1, y, z - 1, x + 1, y, z + 1)) {
			BlockState state = land.getBlockState(pos);
			if (!state.is(Blocks.OBSIDIAN) && !state.is(Blocks.CRYING_OBSIDIAN) && !state.is(Blocks.REINFORCED_DEEPSLATE) && !state.is(Blocks.ANCIENT_DEBRIS) && !state.is(Metals.ADAMANTINE_ORE)) {
				return false;
			}
		}
		return true;
	}

	/** A new shaft for someone who digs here. */
	static Shaft at(ServerLevel land, int x, int z, BlockPos dug) {
		int top = dug.getY() + 2;
		// The block they stand on should not be the ladder's.
		int side = dug.getX() == x && dug.getZ() == z - 1 ? 1 : -1;
		int lid = top;
		// Someone who came in from the side left the rock above whole, and it seals nothing.
		while (lid < top + 2 && !new Shaft(x, z, lid + 1, lid + 1, side).isFull(land, lid + 1)) {
			lid++;
		}
		return new Shaft(x, z, top, lid, side);
	}

	/** Makes room for someone who climbs up, even if a player filled the shaft there. */
	void clearReturn(ServerLevel land) {
		for (int y = RETURN; y <= RETURN + 1; y++) {
			wall(land, new BlockPos(x, y, z + 2 * side));
			if (!land.getBlockState(ladder(y)).is(Blocks.LADDER)) {
				land.setBlockAndUpdate(ladder(y), rung());
			}
		}
	}
}
