package io.github.gwmandrona.dfworlds.terrain;

import java.util.function.IntBinaryOperator;

/**
 * What marks good and evil land, using the closest Minecraft blocks to Dwarf Fortress's plants. Evil land has dead
 * trees, staring eyeballs and wormy tendrils on tainted soil. Good land has feather trees and bright flowers.
 */
final class StrangePlants {
	/** How far above the ground these can reach, including from a trunk higher up a slope. */
	static final int REACH = 24;
	private static final int CELL = 13;
	/** Trees keep this far from their cell's edge, so that each fits in its own cell. */
	private static final int MARGIN = 3;

	private final TerrainInput in;
	private final Noise places;

	StrangePlants(TerrainInput in, long seed) {
		this.in = in;
		places = new Noise(seed);
	}

	/** -1 evil, 0 neutral, 1 good. */
	private int alignment(Column column, IntBinaryOperator now) {
		int evilness = now.applyAsInt(column.tileX(), column.tileY());
		return evilness >= 66 ? -1 : evilness < 33 ? 1 : 0;
	}

	/** Call after the ground is painted. {@code reserved} is true where a site keeps the land clear. */
	void grow(int x, int z, Column column, double patch, Underground.ColumnSource surface, Reserved reserved, Block[] out) {
		grow(x, z, column, patch, surface, reserved, (tileX, tileY) -> in.evilness[in.index(tileX, tileY)], out);
	}

	/** @param evilness of a world tile, if it is not as exported */
	void grow(int x, int z, Column column, double patch, Underground.ColumnSource surface, Reserved reserved, IntBinaryOperator evilness, Block[] out) {
		int alignment = alignment(column, evilness);
		if (column.feature() != Column.Feature.LAND) {
			return;
		}
		int ground = column.groundY();
		boolean soil = at(out, ground) == Block.GRASS || at(out, ground) == Block.PODZOL;
		boolean kept = reserved.at(x, z);
		if (alignment != 0 && soil && !kept) {
			if (alignment < 0 && patch > 0.3) {
				out[ground - DfTerrain.MIN_Y] = Block.SOUL_SOIL;
			} else if (alignment < 0 && patch < -0.35) {
				out[ground - DfTerrain.MIN_Y] = Block.COARSE_DIRT;
			} else if (alignment > 0 && patch > 0.45) {
				out[ground - DfTerrain.MIN_Y] = Block.MOSS;
			}
		}
		tree(x, z, column, surface, reserved, evilness, out);
		if (alignment != 0 && soil && !kept && at(out, ground + 1) == Block.AIR) {
			double roll = places.random(x, z, 7);
			Block plant = Block.AIR;
			if (alignment < 0) {
				boolean tainted = at(out, ground) == Block.SOUL_SOIL;
				plant = roll < (tainted ? 0.12 : 0.03) ? Block.TENDRILS : !tainted && roll > 0.985 ? Block.EYEBALLS : Block.AIR;
			} else {
				plant = roll < 0.02 ? Block.SUN_FLOWER : roll > 0.98 ? Block.BUBBLE_BULB : Block.AIR;
			}
			if (plant != Block.AIR) {
				out[ground + 1 - DfTerrain.MIN_Y] = plant;
			}
		}
	}

	private void tree(int x, int z, Column here, Underground.ColumnSource surface, Reserved reserved, IntBinaryOperator evilness, Block[] out) {
		int cx = Math.floorDiv(x, CELL);
		int cz = Math.floorDiv(z, CELL);
		int trunkX = cx * CELL + MARGIN + (int) (places.random(cx, cz, 1) * (CELL - 2 * MARGIN));
		int trunkZ = cz * CELL + MARGIN + (int) (places.random(cx, cz, 2) * (CELL - 2 * MARGIN));
		int dx = x - trunkX;
		int dz = z - trunkZ;
		double chance = places.random(cx, cz, 3);
		if (Math.max(Math.abs(dx), Math.abs(dz)) > 2 || chance > 0.3) {
			return;
		}
		Column base = dx == 0 && dz == 0 ? here : surface.column(trunkX, trunkZ);
		int alignment = alignment(base, evilness);
		if (alignment == 0 || alignment > 0 && chance > 0.1 || base.feature() != Column.Feature.LAND || !growsTrees(base)
			|| reserved.at(trunkX, trunkZ)) {
			return;
		}
		int height = 5 + (int) (places.random(cx, cz, 4) * 4);
		if (alignment > 0) {
			featherTree(dx, dz, base.groundY(), height, here, out);
		} else {
			deadTree(dx, dz, cx, cz, base.groundY(), height, here, out);
		}
	}

	private static boolean growsTrees(Column column) {
		return switch (column.biome().substring("minecraft:".length())) {
			case "desert", "badlands", "eroded_badlands", "stony_peaks", "snowy_slopes", "frozen_peaks", "jagged_peaks",
				"ice_spikes", "mangrove_swamp", "stony_shore", "mushroom_fields" -> false;
			default -> true;
		};
	}

	private void deadTree(int dx, int dz, int cx, int cz, int ground, int height, Column here, Block[] out) {
		if (dx == 0 && dz == 0) {
			for (int y = 1; y <= height; y++) {
				putIfAir(out, ground + y, here, Block.DEAD_WOOD);
			}
			return;
		}
		// Three bare branches at different heights, each reaching out and then up.
		for (int branch = 0; branch < 3; branch++) {
			int direction = (int) (places.hash(cx, cz, 10 + branch) & 3);
			int bx = direction == 0 ? 1 : direction == 1 ? -1 : 0;
			int bz = direction == 2 ? 1 : direction == 3 ? -1 : 0;
			int y = ground + height - 3 + branch;
			if (dx == bx && dz == bz) {
				putIfAir(out, y, here, Block.DEAD_WOOD);
			} else if (dx == 2 * bx && dz == 2 * bz) {
				putIfAir(out, y, here, Block.DEAD_WOOD);
				putIfAir(out, y + 1, here, Block.DEAD_WOOD);
			}
		}
	}

	private static void featherTree(int dx, int dz, int ground, int height, Column here, Block[] out) {
		int distance = Math.abs(dx) + Math.abs(dz);
		for (int y = 1; y <= height + 2; y++) {
			int fromTop = height + 2 - y;
			int spread = fromTop == 0 ? 0 : fromTop <= 2 ? 1 : fromTop <= 4 ? 2 : -1;
			if (distance == 0 && y <= height) {
				putIfAir(out, ground + y, here, Block.FEATHER_WOOD);
			} else if (distance <= spread + (spread == 2 ? 1 : 0)) {
				putIfAir(out, ground + y, here, Block.FEATHER_LEAVES);
			}
		}
	}

	private static Block at(Block[] out, int y) {
		return out[y - DfTerrain.MIN_Y];
	}

	private static void putIfAir(Block[] out, int y, Column here, Block block) {
		if (y > here.surfaceY() - 1 && y < DfTerrain.MAX_Y && at(out, y) == Block.AIR) {
			out[y - DfTerrain.MIN_Y] = block;
		}
	}

	/** Whether a site keeps the land clear at a block. */
	interface Reserved {
		boolean at(int blockX, int blockZ);
	}
}
