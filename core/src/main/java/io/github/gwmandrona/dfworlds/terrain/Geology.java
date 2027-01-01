package io.github.gwmandrona.dfworlds.terrain;

import io.github.gwmandrona.dfworlds.geo.WorldScale;

/**
 * The rock and its ores. They come from the export if the player ran the mod's DFHack script, see {@link RealRock}.
 * Otherwise they are made up, because DFHack's own export says nothing about geology. Made-up rock follows Dwarf Fortress's own layer rules: sedimentary
 * rock usually lies on top, volcanic areas have extrusive rock there instead, metamorphic rock lies in the middle and
 * the deepest layer is always intrusive. Ores appear in the kinds of rock where Dwarf Fortress puts them.
 */
final class Geology {
	enum Kind { SEDIMENTARY, EXTRUSIVE, METAMORPHIC, INTRUSIVE }

	// Plain stone stands in for shale and gneiss, so cobblestone is available everywhere.
	private static final Block[] SEDIMENTARY = {Block.STONE, Block.LIMESTONE, Block.SANDSTONE, Block.STONE, Block.CHALK};
	private static final Block[] EXTRUSIVE = {Block.ANDESITE, Block.BASALT, Block.TUFF};
	private static final Block[] METAMORPHIC = {Block.SLATE, Block.STONE, Block.SLATE, Block.CHALK};
	private static final Block[] INTRUSIVE = {Block.GRANITE, Block.GABBRO, Block.DIORITE, Block.GABBRO};
	/** The hard and the soft layers of each kind of range. */
	private static final Block[] PALE = {Block.CHALK, Block.CHALK, Block.DIORITE}, GREY = {Block.STONE, Block.STONE, Block.ANDESITE};
	private static final Block[] YELLOW = {Block.SANDSTONE, Block.SANDSTONE, Block.GRANITE}, BROWN = {Block.GRANITE, Block.PACKED_MUD, Block.GRANITE};
	private static final Block[] DARK = {Block.SLATE, Block.SLATE, Block.ANDESITE}, DULL = {Block.STONE, Block.TUFF};
	private static final Block[] SPECKLED = {Block.GRANITE, Block.DIORITE, Block.ANDESITE}, ROUGH = {Block.STONE, Block.STONE, Block.GRANITE};
	private static final Block[] FLOWS = {Block.COARSE_BASALT, Block.GABBRO, Block.ANDESITE}, ASH = {Block.TUFF, Block.BASALT, Block.ANDESITE};
	private static final int STRATUM = 18;
	private static final int VEIN_CELL = 10;
	/** Provinces of rock are about this many world tiles across. */
	private static final double PROVINCE = 5;

	/** How far, in blocks, the border between two exported profiles strays from the edge of a tile. */
	private static final double BORDER_BEND = 90;

	private final TerrainInput in;
	private final WorldScale scale;
	private final double blocksPerTile;
	/** Per profile, with null for one without rock. Null if the export has no rock layers. */
	private final RealRock[] real;
	private final Noise provinces;
	private final Noise folds;
	private final Noise strata;
	private final Noise veins;

	/** Above this height the rock is that of the range. Below it are the ores that every country needs. */
	private static final int FOOT = 96;
	private final Relief relief;

	Geology(TerrainInput in, WorldScale scale, long seed, Relief relief) {
		this.relief = relief;
		this.in = in;
		this.scale = scale;
		blocksPerTile = scale.blocksPerTile();
		real = in.rock == null ? null : in.rock.profiles().stream().map(RealRock::of).toArray(RealRock[]::new);
		provinces = new Noise(seed);
		folds = new Noise(seed + 101);
		strata = new Noise(seed + 102);
		veins = new Noise(seed + 103);
	}

	/**
	 * The parts of a column's rock that do not depend on height. With real rock only the last two matter.
	 *
	 * @param surface the height that the exported layers are counted down from
	 */
	record Rocks(int province, Kind top, int topBottomY, int middleBottomY, double fold, RealRock real, double surface, Relief.Massif massif, boolean[] walls) {
		Kind kind(int y) {
			if (massif != null && y + fold / 2 > FOOT) {
				return switch (massif) {
					case LIMESTONE, SANDSTONE -> Kind.SEDIMENTARY;
					case SLATE -> Kind.METAMORPHIC;
					case GRANITE -> Kind.INTRUSIVE;
					case LAVA -> Kind.EXTRUSIVE;
				};
			}
			return y > topBottomY ? top : y > middleBottomY ? Kind.METAMORPHIC : Kind.INTRUSIVE;
		}

		double depth(int y) {
			return (surface - y) / (surface - Underground.MAGMA_SEA_FLOOR);
		}
	}

	Rocks rocks(int blockX, int blockZ, int tile, int groundY) {
		RealRock exported = realRock(blockX, blockZ);
		if (exported != null) {
			// Layers rise under mountains, but less than the ground does.
			double surface = DfTerrain.SEA_LEVEL + 0.6 * (groundY - DfTerrain.SEA_LEVEL)
				+ 10 * folds.fbm(blockX / 220.0, blockZ / 220.0 + 90, 2);
			return new Rocks(0, Kind.INTRUSIVE, 0, 0, 0, exported, surface, null, null);
		}
		if (relief != null) {
			int where = relief.province(blockX, blockZ);
			double fold = relief.fold(blockX, blockZ);
			boolean[] walls = new boolean[DfTerrain.MAX_Y / Relief.BED + 10];
			for (int layer = Math.max(0, (int) ((FOOT - 40 + fold) / Relief.BED)); layer <= (groundY + fold) / Relief.BED && layer < walls.length; layer++) {
				walls[layer] = relief.hardness(blockX, blockZ, layer) > 0.25;
			}
			Kind above = in.volcanism[tile] >= 85 || in.peak[tile] == 2 || Noise.unit(Noise.mix(where + 1L)) >= 0.8 ? Kind.EXTRUSIVE : Kind.SEDIMENTARY;
			return new Rocks(where, above, (int) (8 + 26 * folds.fbm(blockX / 300.0, blockZ / 300.0, 2)), (int) (-95 + 26 * folds.fbm(blockX / 340.0 + 50, blockZ / 340.0, 2)),
				fold, null, 0, relief.massif(where, tile), walls);
		}
		double u = blockX / blocksPerTile / PROVINCE + 0.15 * folds.at(blockX / 130.0, blockZ / 130.0);
		double v = blockZ / blocksPerTile / PROVINCE + 0.15 * folds.at(blockX / 130.0 + 70, blockZ / 130.0);
		int cellX = (int) Math.floor(u);
		int cellZ = (int) Math.floor(v);
		int province = 0;
		double best = Double.MAX_VALUE;
		for (int z = cellZ - 1; z <= cellZ + 1; z++) {
			for (int x = cellX - 1; x <= cellX + 1; x++) {
				double dx = x + provinces.random(x, z, 1) - u;
				double dz = z + provinces.random(x, z, 2) - v;
				double distance = dx * dx + dz * dz;
				if (distance < best) {
					best = distance;
					province = (int) provinces.hash(x, z, 3);
				}
			}
		}
		boolean volcanic = in.volcanism[tile] >= 85 || in.peak[tile] == 2;
		Kind top = volcanic ? Kind.EXTRUSIVE : Noise.unit(Noise.mix(province)) < 0.8 ? Kind.SEDIMENTARY : Kind.EXTRUSIVE;
		return new Rocks(province, top,
			(int) (8 + 26 * folds.fbm(blockX / 300.0, blockZ / 300.0, 2)),
			(int) (-95 + 26 * folds.fbm(blockX / 340.0 + 50, blockZ / 340.0, 2)),
			14 * folds.fbm(blockX / 220.0, blockZ / 220.0 + 90, 2), null, 0, null, null);
	}

	private RealRock realRock(int blockX, int blockZ) {
		if (real == null) {
			return null;
		}
		int x = blockX + (int) (BORDER_BEND * folds.fbm(blockX / 150.0 + 30, blockZ / 150.0, 3));
		int z = blockZ + (int) (BORDER_BEND * folds.fbm(blockX / 150.0, blockZ / 150.0 + 60, 3));
		int tileX = Math.clamp((int) Math.floor(scale.tileX(x)), 0, in.width - 1);
		int tileY = Math.clamp((int) Math.floor(scale.tileY(z)), 0, in.height - 1);
		int profile = in.rock.profileOfTile().get(in.index(tileX, tileY));
		return profile >= 0 && profile < real.length ? real[profile] : null;
	}

	Block rockAt(Rocks rocks, int y) {
		if (rocks.real != null) {
			return rocks.real.rock(rocks.depth(y));
		}
		if (rocks.massif != null && y + rocks.fold / 2 > FOOT) {
			double bed = (y + rocks.fold) / Relief.BED;
			int layer = (int) Math.floor(bed);
			boolean hard = bed - layer >= Relief.SOFT && layer >= 0 && layer < rocks.walls.length && rocks.walls[layer];
			Block[] range = switch (rocks.massif) {
				case LIMESTONE -> hard ? PALE : GREY;
				case SANDSTONE -> hard ? YELLOW : BROWN;
				case SLATE -> hard ? DARK : DULL;
				case GRANITE -> hard ? SPECKLED : ROUGH;
				case LAVA -> hard ? FLOWS : ASH;
			};
			return range[(int) Math.floorMod(hard ? strata.hash(rocks.province, layer, 5) : strata.hash(rocks.province, Math.floorDiv(layer, 3), 6), (long) range.length)];
		}
		Block[] choices = switch (rocks.kind(y)) {
			case SEDIMENTARY -> SEDIMENTARY;
			case EXTRUSIVE -> EXTRUSIVE;
			case METAMORPHIC -> METAMORPHIC;
			case INTRUSIVE -> INTRUSIVE;
		};
		int stratum = (int) Math.floor((y + rocks.fold) / STRATUM);
		return choices[(int) Math.floorMod(strata.hash(rocks.province, stratum, 0), (long) choices.length)];
	}

	/** The rock at a point, or the ore of a vein that crosses it. Each vein stays inside its own cell. */
	Block veinOr(Rocks rocks, int x, int y, int z, Block rock) {
		return veinOr(rocks, x, y, z, rock, false);
	}

	/** @param old as it was when tin and adamantine were the only ores of the mod */
	Block veinOr(Rocks rocks, int x, int y, int z, Block rock, boolean old) {
		int cx = Math.floorDiv(x, VEIN_CELL);
		int cy = Math.floorDiv(y, VEIN_CELL);
		int cz = Math.floorDiv(z, VEIN_CELL);
		long h = veins.hash(cx, cy, cz);
		if ((h & 1023) > 380) {
			return rock;
		}
		double radius = 1.4 + ((h >> 10) & 255) / 255.0 * 1.4;
		double room = VEIN_CELL - 1 - 2 * radius;
		double dx = x - cx * VEIN_CELL - radius - ((h >> 18) & 255) / 255.0 * room;
		double dy = y - cy * VEIN_CELL - radius - ((h >> 26) & 255) / 255.0 * room;
		double dz = z - cz * VEIN_CELL - radius - ((h >> 34) & 255) / 255.0 * room;
		if (dx * dx + dy * dy * 1.6 + dz * dz > radius * radius) {
			return rock;
		}
		double roll = ((h >> 42) & 1023) / 1024.0;
		if (rocks.real != null) {
			return rocks.real.vein(rocks.depth(y), roll, old);
		}
		Block late = old ? null : lateOre(rocks.kind(y), rock, roll);
		return late != null ? late : ore(rocks.kind(y), rock, roll);
	}

	/** What stands in older land in place of this block, or null if it is the same there. Tin came to the mod late. */
	Block before(Rocks rocks, int y, Block now) {
		if (now != Block.TIN_ORE && now != Block.DEEP_TIN_ORE) {
			return null;
		}
		// Tin from an export used to be copper. Where it is made up, there was only rock.
		return rocks.real == null ? rockAt(rocks, y) : now == Block.TIN_ORE ? Block.COPPER_ORE : Block.DEEP_COPPER_ORE;
	}

	/** Whether ore in this rock looks right as deepslate ore. */
	static boolean isDeep(Block rock) {
		return rock == Block.SLATE || rock == Block.GABBRO || rock == Block.BASALT;
	}

	/** The veins that hold one of the newer metals, in place of what {@link #ore} says. Null for the others. */
	private static Block lateOre(Kind kind, Block rock, double roll) {
		boolean deep = isDeep(rock);
		return switch (kind) {
			// Sphalerite and galena, in place of a little coal and iron.
			case SEDIMENTARY -> roll < 0.06 ? pick(deep, Block.ZINC_ORE, Block.DEEP_ZINC_ORE) : roll >= 0.66 && roll < 0.72 ? pick(deep, Block.LEAD_ORE, Block.DEEP_LEAD_ORE) : null;
			// Native silver and bismuthinite.
			case EXTRUSIVE -> roll < 0.82 ? null : roll < 0.91 ? pick(deep, Block.SILVER_ORE, Block.DEEP_SILVER_ORE) : roll < 0.97 ? pick(deep, Block.BISMUTH_ORE, Block.DEEP_BISMUTH_ORE) : null;
			case METAMORPHIC -> roll < 0.7 ? null : roll < 0.77 ? pick(deep, Block.SILVER_ORE, Block.DEEP_SILVER_ORE) : roll < 0.84 ? pick(deep, Block.ZINC_ORE, Block.DEEP_ZINC_ORE)
				: roll < 0.91 ? pick(deep, Block.LEAD_ORE, Block.DEEP_LEAD_ORE) : null;
			// Garnierite, bismuthinite, and native platinum, the rarest of them.
			case INTRUSIVE -> roll < 0.84 ? null : roll < 0.92 ? pick(deep, Block.NICKEL_ORE, Block.DEEP_NICKEL_ORE) : roll < 0.97 ? pick(deep, Block.BISMUTH_ORE, Block.DEEP_BISMUTH_ORE)
				: pick(deep, Block.PLATINUM_ORE, Block.DEEP_PLATINUM_ORE);
		};
	}

	private static Block ore(Kind kind, Block rock, double roll) {
		boolean deep = isDeep(rock);
		return switch (kind) {
			// Coal, limonite and magnetite; malachite; lapis lazuli; cinnabar; and tin that water washed there.
			case SEDIMENTARY -> roll < 0.4 ? Block.COAL_ORE : roll < 0.72 ? Block.IRON_ORE : roll < 0.84 ? Block.COPPER_ORE
				: roll < 0.9 ? Block.LAPIS_ORE : roll < 0.95 ? Block.REDSTONE_ORE : Block.TIN_ORE;
			// Native copper, hematite, native gold, cassiterite.
			case EXTRUSIVE -> roll < 0.35 ? pick(deep, Block.COPPER_ORE, Block.DEEP_COPPER_ORE)
				: roll < 0.6 ? pick(deep, Block.IRON_ORE, Block.DEEP_IRON_ORE)
				: roll < 0.72 ? pick(deep, Block.GOLD_ORE, Block.DEEP_GOLD_ORE)
				: roll < 0.82 ? pick(deep, Block.TIN_ORE, Block.DEEP_TIN_ORE) : rock;
			case METAMORPHIC -> roll < 0.18 ? pick(deep, Block.REDSTONE_ORE, Block.DEEP_REDSTONE_ORE)
				: roll < 0.34 ? pick(deep, Block.COPPER_ORE, Block.DEEP_COPPER_ORE)
				: roll < 0.44 ? pick(deep, Block.LAPIS_ORE, Block.DEEP_LAPIS_ORE)
				: roll < 0.54 ? pick(deep, Block.IRON_ORE, Block.DEEP_IRON_ORE)
				: roll < 0.6 ? pick(deep, Block.GOLD_ORE, Block.DEEP_GOLD_ORE)
				: roll < 0.7 ? pick(deep, Block.TIN_ORE, Block.DEEP_TIN_ORE) : rock;
			// Native gold, tetrahedrite, beryl, diamonds only in gabbro, and cassiterite.
			case INTRUSIVE -> roll < 0.2 ? pick(deep, Block.GOLD_ORE, Block.DEEP_GOLD_ORE)
				: roll < 0.32 ? pick(deep, Block.COPPER_ORE, Block.DEEP_COPPER_ORE)
				: roll < 0.42 ? pick(deep, Block.REDSTONE_ORE, Block.DEEP_REDSTONE_ORE)
				: roll < 0.48 ? pick(deep, Block.EMERALD_ORE, Block.DEEP_EMERALD_ORE)
				: roll < 0.68 && rock == Block.GABBRO ? Block.DEEP_DIAMOND_ORE
				: roll >= 0.68 && roll < 0.84 ? pick(deep, Block.TIN_ORE, Block.DEEP_TIN_ORE) : rock;
		};
	}

	private static Block pick(boolean deep, Block normal, Block inDeepRock) {
		return deep ? inDeepRock : normal;
	}
}
