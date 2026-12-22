package io.github.gwmandrona.dfworlds.terrain;

/**
 * Made-up rock, because the export says nothing about geology. It follows Dwarf Fortress's own layer rules: sedimentary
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
	private static final int STRATUM = 18;
	private static final int VEIN_CELL = 10;
	/** Provinces of rock are about this many world tiles across. */
	private static final double PROVINCE = 5;

	private final TerrainInput in;
	private final double blocksPerTile;
	private final Noise provinces;
	private final Noise folds;
	private final Noise strata;
	private final Noise veins;

	Geology(TerrainInput in, int blocksPerTile, long seed) {
		this.in = in;
		this.blocksPerTile = blocksPerTile;
		provinces = new Noise(seed);
		folds = new Noise(seed + 101);
		strata = new Noise(seed + 102);
		veins = new Noise(seed + 103);
	}

	/** The parts of a column's rock that do not depend on height. */
	record Rocks(int province, Kind top, int topBottomY, int middleBottomY, double fold) {
		Kind kind(int y) {
			return y > topBottomY ? top : y > middleBottomY ? Kind.METAMORPHIC : Kind.INTRUSIVE;
		}
	}

	Rocks rocks(int blockX, int blockZ, int tile) {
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
			14 * folds.fbm(blockX / 220.0, blockZ / 220.0 + 90, 2));
	}

	Block rockAt(Rocks rocks, int y) {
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
		return ore(rocks.kind(y), rock, ((h >> 42) & 1023) / 1024.0);
	}

	private static Block ore(Kind kind, Block rock, double roll) {
		boolean deep = rock == Block.SLATE || rock == Block.GABBRO || rock == Block.BASALT;
		return switch (kind) {
			// Coal, limonite and magnetite; malachite; lapis lazuli; cinnabar.
			case SEDIMENTARY -> roll < 0.4 ? Block.COAL_ORE : roll < 0.72 ? Block.IRON_ORE : roll < 0.84 ? Block.COPPER_ORE
				: roll < 0.9 ? Block.LAPIS_ORE : roll < 0.95 ? Block.REDSTONE_ORE : rock;
			// Native copper, hematite, native gold.
			case EXTRUSIVE -> roll < 0.35 ? pick(deep, Block.COPPER_ORE, Block.DEEP_COPPER_ORE)
				: roll < 0.6 ? pick(deep, Block.IRON_ORE, Block.DEEP_IRON_ORE)
				: roll < 0.72 ? pick(deep, Block.GOLD_ORE, Block.DEEP_GOLD_ORE) : rock;
			case METAMORPHIC -> roll < 0.18 ? pick(deep, Block.REDSTONE_ORE, Block.DEEP_REDSTONE_ORE)
				: roll < 0.34 ? pick(deep, Block.COPPER_ORE, Block.DEEP_COPPER_ORE)
				: roll < 0.44 ? pick(deep, Block.LAPIS_ORE, Block.DEEP_LAPIS_ORE)
				: roll < 0.54 ? pick(deep, Block.IRON_ORE, Block.DEEP_IRON_ORE)
				: roll < 0.6 ? pick(deep, Block.GOLD_ORE, Block.DEEP_GOLD_ORE) : rock;
			// Native gold, tetrahedrite, beryl, and diamonds only in gabbro.
			case INTRUSIVE -> roll < 0.2 ? pick(deep, Block.GOLD_ORE, Block.DEEP_GOLD_ORE)
				: roll < 0.32 ? pick(deep, Block.COPPER_ORE, Block.DEEP_COPPER_ORE)
				: roll < 0.42 ? pick(deep, Block.REDSTONE_ORE, Block.DEEP_REDSTONE_ORE)
				: roll < 0.48 ? pick(deep, Block.EMERALD_ORE, Block.DEEP_EMERALD_ORE)
				: roll < 0.68 && rock == Block.GABBRO ? Block.DEEP_DIAMOND_ORE : rock;
		};
	}

	private static Block pick(boolean deep, Block normal, Block inDeepRock) {
		return deep ? inDeepRock : normal;
	}
}
