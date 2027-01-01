package io.github.gwmandrona.dfworlds.terrain;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.BlockColumn;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;

/**
 * What Minecraft itself adds to one chunk of our land before plants grow: its caves and ravines, room around its buried
 * places, and the patterns on the ground of the biomes that have some of their own.
 */
final class Finish {
	/** Biomes whose ground Minecraft paints with more than one kind of soil. All others are painted by the core. */
	private static final Set<ResourceKey<Biome>> PAINTED = Set.of(Biomes.BADLANDS, Biomes.ERODED_BADLANDS, Biomes.WOODED_BADLANDS, Biomes.OLD_GROWTH_PINE_TAIGA,
		Biomes.OLD_GROWTH_SPRUCE_TAIGA, Biomes.WINDSWEPT_SAVANNA, Biomes.WINDSWEPT_GRAVELLY_HILLS, Biomes.DESERT, Biomes.BEACH, Biomes.SNOWY_BEACH,
		Biomes.STONY_SHORE, Biomes.DAPPLED_FOREST, Biomes.FROZEN_PEAKS, Biomes.SNOWY_SLOPES, Biomes.GROVE, Biomes.MUSHROOM_FIELDS, Biomes.WARM_OCEAN,
		Biomes.LUKEWARM_OCEAN, Biomes.DEEP_LUKEWARM_OCEAN, Biomes.OCEAN, Biomes.DEEP_OCEAN, Biomes.COLD_OCEAN, Biomes.DEEP_COLD_OCEAN);
	private static final Set<ResourceKey<Biome>> BANDED = Set.of(Biomes.BADLANDS, Biomes.ERODED_BADLANDS, Biomes.WOODED_BADLANDS);
	private static final Set<ResourceKey<Biome>> SNOWY = Set.of(Biomes.FROZEN_PEAKS, Biomes.SNOWY_SLOPES, Biomes.GROVE);
	private static final int BAND_DEPTH = 40, SOIL_DEPTH = 7;
	private static final int REACH = 8;

	private final DfTerrain terrain;
	private final ChunkAccess chunk;
	private final RandomState random;
	private final int startX, startZ;
	private final CarvingMask carved;
	private final Beardifier rooms;
	private final MaterialRuleContext context;
	private final RuleEvaluator rule;
	private final Map<Holder<Biome>, ResourceKey<Biome>> keys = new HashMap<>();

	Finish(DfTerrain terrain, ChunkAccess chunk, RandomState random, StructureManager structures, WorldGenRegion region, Set<Holder<Biome>> biomes) {
		this.terrain = terrain;
		this.chunk = chunk;
		this.random = random;
		ChunkPos pos = chunk.getPos();
		startX = pos.getMinBlockX();
		startZ = pos.getMinBlockZ();
		carved = carve(region);
		rooms = Beardifier.forStructuresInChunk(structures, pos);
		DensityVolume volume = new DensityVolume(16, DfTerrain.MAX_Y - DfTerrain.MIN_Y, 16, startX, DfTerrain.MIN_Y, startZ);
		context = new MaterialRuleContext(random.materialSystem(), random, volume, random.samplersWithContext(SamplerContext.EMPTY_UNCACHED), chunk, biomes);
		rule = region.registryAccess().lookupOrThrow(Registries.MATERIAL_RULE).getOrThrow(ResourceKey.create(Registries.MATERIAL_RULE, Identifier.parse("minecraft:overworld/surface"))).value().compile(context);
	}

	/** Every biome above ground has the same three carvers, so those of the plains do for all. */
	private CarvingMask carve(WorldGenRegion region) {
		CarvingMask mask = new CarvingMask(DfTerrain.MIN_Y + 8, DfTerrain.MAX_Y - 8);
		WorldgenRandom dice = new WorldgenRandom(new LegacyRandomSource(0));
		ChunkPos pos = chunk.getPos();
		var carvers = region.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS).value().getGenerationSettings().getCarvers();
		for (int x = pos.x() - REACH; x <= pos.x() + REACH; x++) {
			for (int z = pos.z() - REACH; z <= pos.z() + REACH; z++) {
				int index = 0;
				for (Holder<WorldCarver> carver : carvers) {
					dice.setLargeFeatureSeed(random.seed() + index++, x, z);
					if (carver.value().isStartChunk(dice)) carver.value().carve(random.verticalAnchors(), dice, pos, new ChunkPos(x, z), mask);
				}
			}
		}
		return mask;
	}

	/** Changes one column that {@link DfTerrain#fill} made, before it goes into the chunk. */
	void hollow(int x, int z, Column here, Block[] blocks) {
		CarvingMask.Column mask = carved.getColumn(x, z);
		DfTerrain.Digger digger = null;
		int ground = here.groundY();
		for (int y = ground; y > DfTerrain.MIN_Y + 8; y--) {
			if (!mask.isCarved(y)) continue;
			if (digger == null) digger = terrain.digger(startX + x, startZ + z);
			digger.dig(y, blocks);
		}
		if (rooms == Beardifier.EMPTY) return;
		for (int y = DfTerrain.MIN_Y + 8; y < ground - 3; y++) {
			float push = rooms.sampleValue(SamplerContext.EMPTY_UNCACHED, startX + x, y, startZ + z);
			if (push < -0.09F) {
				blocks[y - DfTerrain.MIN_Y] = Block.AIR;
			} else if (push > 0.09F && isOpen(blocks[y - DfTerrain.MIN_Y])) {
				blocks[y - DfTerrain.MIN_Y] = y < 0 ? Block.SLATE : Block.STONE;
			}
		}
	}

	private static boolean isOpen(Block block) {
		return block == Block.AIR || block == Block.WATER || block == Block.LAVA;
	}

	/** Paints one column that is already in the chunk. */
	void paint(int x, int z, Column here, Block[] blocks) {
		int blockX = startX + x, blockZ = startZ + z;
		int ground = here.groundY();
		ResourceKey<Biome> biome = key(chunk.getBiome(blockX, ground, blockZ));
		boolean surface = PAINTED.contains(biome) && here.feature() != Column.Feature.ROAD && here.feature() != Column.Feature.CRATER && isLoose(blocks[ground - DfTerrain.MIN_Y]);
		boolean below = false;
		for (int y = DfTerrain.SEA_LEVEL - 220; y < ground - 8 && !below; y += 4) below = isBanded(blockX, y, blockZ);
		if (!surface && !below) return;
		NoiseColumn column = shape(here, blocks);
		if (surface && biome == Biomes.ERODED_BADLANDS && here.feature() == Column.Feature.LAND && terrain.wildness(blockX, blockZ) == 1) {
			random.materialSystem().surfaceExtensions().extendErodedBadlands(column, blockX, blockZ);
		}
		context.updateXZ(blockX, blockZ, slope(blockX, blockZ, true), slope(blockX, blockZ, false));
		int depth = BANDED.contains(biome) ? BAND_DEPTH : SOIL_DEPTH;
		int above = 0;
		int fluid = Integer.MIN_VALUE;
		int floor = below ? DfTerrain.MIN_Y + 8 : ground - depth;
		int top = Math.max(ground, column.topBlockY());
		for (int y = Math.max(top, here.waterY()); y > floor; y--) {
			BlockState shape = column.getBlock(y);
			if (shape == NoiseColumn.AIR) {
				above = 0;
				fluid = Integer.MIN_VALUE;
				continue;
			}
			if (shape != NoiseColumn.SOLID) {
				if (fluid == Integer.MIN_VALUE) fluid = y + 1;
				continue;
			}
			above++;
			boolean soil = surface && y > ground - depth && (y > ground || isLoose(blocks[y - DfTerrain.MIN_Y]));
			if (!soil && (!below || y > ground - 8 || (above > 5 && column.isSolid(y - 1) && column.isSolid(y - 3)) || !isBanded(blockX, y, blockZ))) continue;
			int under = 1;
			while (under < 8 && column.isSolid(y - under)) under++;
			context.updateY(above, under, fluid, y);
			BlockState now = rule.tryApply(blockX, y, blockZ);
			if (now == null) {
				if (y > ground) put(blockX, y, blockZ, DfChunkGenerator.stateOf(Block.TERRACOTTA));
				continue;
			}
			// How steep is too steep for snow, the core knows better.
			if (SNOWY.contains(biome) && soil && !now.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW) && !now.is(net.minecraft.world.level.block.Blocks.ICE) && !now.is(net.minecraft.world.level.block.Blocks.PACKED_ICE)) continue;
			put(blockX, y, blockZ, now);
		}
	}

	/** Icebergs as Minecraft makes them. */
	void freeze(int x, int z, Column here) {
		int blockX = startX + x, blockZ = startZ + z;
		Holder<Biome> biome = chunk.getBiome(blockX, DfTerrain.SEA_LEVEL, blockZ);
		if (here.feature() != Column.Feature.OCEAN || !biome.is(Biomes.FROZEN_OCEAN) && !biome.is(Biomes.DEEP_FROZEN_OCEAN)) return;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(blockX, 0, blockZ);
		random.materialSystem().surfaceExtensions().extendFrozenOcean(here.groundY() + 1, biome.value(), new BlockColumn() {
			@Override
			public BlockState getBlock(int y) {
				return chunk.getBlockState(pos.setY(y));
			}

			@Override
			public void setBlock(int y, BlockState state) {
				put(blockX, y, blockZ, state);
			}
		}, blockX, blockZ, DfTerrain.SEA_LEVEL + 1);
	}

	private static NoiseColumn shape(Column here, Block[] blocks) {
		NoiseColumn column = new NoiseColumn(DfTerrain.MIN_Y, DfTerrain.MAX_Y - DfTerrain.MIN_Y);
		int top = Math.min(DfTerrain.MAX_Y - 1, here.surfaceY());
		for (int y = DfTerrain.MIN_Y; y <= top; y++) {
			Block block = blocks[y - DfTerrain.MIN_Y];
			if (block == Block.WATER || block == Block.LAVA || block == Block.WATERFALL || block == Block.WATERFALL_TOP) {
				column.setFluid(y, DfChunkGenerator.stateOf(block == Block.LAVA ? Block.LAVA : Block.WATER));
			} else if (block != Block.AIR && y <= here.groundY()) {
				column.setSolid(y);
			}
		}
		return column;
	}

	/** Straight into the section, because the generator holds all of them while it works. */
	private void put(int x, int y, int z, BlockState state) {
		chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x & 15, y & 15, z & 15, state, false);
	}

	private int slope(int x, int z, boolean east) {
		return east ? terrain.column(x + 1, z).groundY() - terrain.column(x - 1, z).groundY() : terrain.column(x, z + 1).groundY() - terrain.column(x, z - 1).groundY();
	}

	private boolean isBanded(int x, int y, int z) {
		Holder<Biome> biome = chunk.getBiome(x, y, z);
		ResourceKey<Biome> key = key(biome);
		return key == Biomes.SULFUR_CAVES || key == Biomes.ICE_CAVES;
	}

	private ResourceKey<Biome> key(Holder<Biome> biome) {
		return keys.computeIfAbsent(biome, holder -> holder.unwrapKey().orElseThrow());
	}

	private static boolean isLoose(Block block) {
		return switch (block) {
			case GRASS, DIRT, COARSE_DIRT, PODZOL, SAND, SANDSTONE, RED_SAND, TERRACOTTA, SNOW, MUD -> true;
			case GRAVEL, CLAY -> true;
			default -> false;
		};
	}
}
