package io.github.gwmandrona.dfworlds.terrain;

/**
 * The trees and plants that make each cavern layer its own place, using the closest Minecraft blocks to Dwarf Fortress's.
 * They came later than the caverns: see {@link DfTerrain#newGrowth} for land that was made without them.
 */
final class CavernGrowth {
	/** Trees stay within this distance of their trunk. */
	static final int REACH = 3;
	/** How much of the ground has plants where they stand thickest. */
	private static final double THICKEST = 0.22;

	/** Each shape answers for one block, sideways from the trunk and up from the ground. */
	private enum Tree {
		/** A pale trunk under a wide pale cap. */
		TOWER_CAP(9, 5) {
			@Override
			Block at(int dx, int dz, int y, int height, long hash) {
				int far = Math.max(Math.abs(dx), Math.abs(dz));
				boolean corner = Math.abs(dx) == far && Math.abs(dz) == far && far > 0;
				int down = height - y;
				boolean cap = down == 0 ? far <= 1 : down == 1 ? far == 2 || far == 3 && !corner && Math.min(Math.abs(dx), Math.abs(dz)) <= 1 : down == 2 && far == 3 && !corner;
				return cap || far == 0 && down > 0 ? Block.MUSHROOM_STEM : null;
			}
		},
		/** Yellow wood with shelves of fungus on alternate sides. */
		FUNGIWOOD(7, 5) {
			@Override
			Block at(int dx, int dz, int y, int height, long hash) {
				if (dx == 0 && dz == 0) {
					return y <= height ? Block.FUNGIWOOD : null;
				}
				int level = y / 2;
				if (y < 3 || y % 2 == 0 || y > height) {
					return null;
				}
				int side = (int) (hash + level) & 3;
				int out = side == 0 ? dx : side == 1 ? dz : side == 2 ? -dx : -dz;
				int across = side % 2 == 0 ? dz : dx;
				return out >= 0 && out <= 2 && Math.abs(across) <= (out == 2 ? 0 : 1) && (out > 0 || across != 0) ? Block.FUNGIWOOD_SHELF : null;
			}
		},
		/** Teal arms with drooping ends that shed spores. */
		SPORE_TREE(6, 4) {
			@Override
			Block at(int dx, int dz, int y, int height, long hash) {
				int far = Math.max(Math.abs(dx), Math.abs(dz));
				if (far == 0) {
					return y < height ? Block.SPORE_WOOD : y == height ? Block.SPORE_CAP : null;
				}
				boolean arm = dx == 0 || dz == 0;
				if (arm && far == 1 && y == height - 1) {
					return Block.SPORE_WOOD;
				}
				if (y == height && far <= 2 && Math.abs(dx) + Math.abs(dz) <= 3 || arm && far == 3 && y == height - 1) {
					return Block.SPORE_CAP;
				}
				return arm && far == 2 && y == height - 1 ? Block.SPORES : null;
			}
		},
		/** A hollow tube, open at the top. */
		TUNNEL_TUBE(5, 7) {
			@Override
			Block at(int dx, int dz, int y, int height, long hash) {
				return Math.max(Math.abs(dx), Math.abs(dz)) == 1 && y <= height - (int) ((hash >> 8 + (dx + 1) * 3 + dz) & 1) ? Block.TUBE : null;
			}
		},
		/** Cold to the touch, whatever is around it. */
		NETHER_CAP(6, 4) {
			@Override
			Block at(int dx, int dz, int y, int height, long hash) {
				int around = Math.abs(dx) + Math.abs(dz);
				if (around == 0 && y < height) {
					return Block.PACKED_ICE;
				}
				return y == height && around <= 2 || y == height - 1 && (around == 3 || around == 2 && dx * dz == 0) ? Block.COLD_CAP : null;
			}
		},
		/** A wide black cap on a black trunk. */
		BLACK_CAP(6, 4) {
			@Override
			Block at(int dx, int dz, int y, int height, long hash) {
				int far = Math.max(Math.abs(dx), Math.abs(dz));
				if (far == 0 && y < height) {
					return Block.DEAD_WOOD;
				}
				return y == height && far <= 2 || y == height - 1 && far == 3 && Math.abs(dx) + Math.abs(dz) < 6 ? Block.BLACK_CAP : null;
			}
		},
		/** Bare, red and crooked. It needs no soil. */
		BLOOD_THORN(5, 4) {
			@Override
			Block at(int dx, int dz, int y, int height, long hash) {
				if (dx == 0 && dz == 0) {
					return y <= height ? Block.THORN_WOOD : null;
				}
				for (int branch = 0; branch < 4; branch++) {
					int side = (int) (hash >> branch * 2) & 3;
					int bx = side == 0 ? 1 : side == 1 ? -1 : 0;
					int bz = side == 2 ? 1 : side == 3 ? -1 : 0;
					int from = height - 4 + branch;
					if (from > 0 && (dx == bx && dz == bz && y == from || dx == 2 * bx && dz == 2 * bz && (y == from || y == from + 1))) {
						return Block.THORN_WOOD;
					}
				}
				return null;
			}
		};

		private final int least;
		private final int more;

		/** Heights run from {@code least} to {@code least + more - 1}. */
		Tree(int least, int more) {
			this.least = least;
			this.more = more;
		}

		/** Null where the tree has nothing. The ground is at y 0. */
		abstract Block at(int dx, int dz, int y, int height, long hash);
	}

	private final Noise places;
	private final Noise patches;

	CavernGrowth(long seed) {
		places = new Noise(seed);
		patches = new Noise(seed + 1);
	}

	/** What grows in a square of ground where the first cavern trees left {@code roll} between 0 and 1 unused, or null. */
	private static Tree tree(int layer, double roll) {
		return switch (layer) {
			case 0 -> roll < 0.18 ? Tree.TOWER_CAP : roll < 0.28 ? Tree.FUNGIWOOD : null;
			case 1 -> roll < 0.22 ? Tree.SPORE_TREE : roll < 0.4 ? Tree.TUNNEL_TUBE : null;
			default -> roll < 0.17 ? Tree.NETHER_CAP : roll < 0.32 ? Tree.BLACK_CAP : roll < 0.45 ? Tree.BLOOD_THORN : null;
		};
	}

	/**
	 * The part of a tree that stands in one column.
	 *
	 * @param roll    see {@link #tree}
	 * @param here    the cavern in this column
	 * @param base    the cavern where the trunk stands, which is dry there
	 */
	void tree(int layer, double roll, int dx, int dz, int trunkX, int trunkZ, Underground.Cavern here, Underground.Cavern base, Block[] out) {
		Tree tree = tree(layer, roll);
		if (tree == null) {
			return;
		}
		long hash = places.hash(trunkX, layer, trunkZ);
		int height = tree.least + (int) ((hash >>> 40) % tree.more);
		if (base.ceiling() - base.floor() < height + 3) {
			return;
		}
		for (int y = 1; y <= height + 1; y++) {
			Block block = tree.at(dx, dz, y, height, hash);
			int at = base.floor() + y;
			if (block != null && at > here.floor() && at < here.ceiling() && out[at - DfTerrain.MIN_Y] == Block.AIR) {
				out[at - DfTerrain.MIN_Y] = block;
			}
		}
	}

	/** One small plant, if the ground is dry and nothing stands there. They grow in patches of a kind. */
	void plant(int layer, int x, int z, Underground.Cavern here, Block[] out) {
		int at = here.floor() + 1 - DfTerrain.MIN_Y;
		if (out[at] != Block.AIR || here.ceiling() - here.floor() < 3) {
			return;
		}
		double thick = Noise.smooth(patches.at(x / 17.0 + layer * 500, z / 17.0), 0.05, 0.6) * THICKEST + 0.004;
		if (places.random(x, 100 + layer, z) >= thick) {
			return;
		}
		Block[] kinds = switch (layer) {
			case 0 -> new Block[] {Block.PLUMP_HELMET, Block.CAVE_WHEAT, Block.SWEET_POD};
			case 1 -> new Block[] {Block.PIG_TAIL, Block.PLUMP_HELMET, Block.DIMPLE_CUP};
			default -> new Block[] {Block.QUARRY_BUSH, Block.DIMPLE_CUP, Block.PLUMP_HELMET};
		};
		double kind = patches.at(x / 41.0, z / 41.0 + layer * 500) * 1.6 + 0.5 + (places.random(x, 200 + layer, z) - 0.5) * 0.4;
		out[at] = kinds[(int) Noise.clamp(kind * 3, 0, 2)];
	}
}
