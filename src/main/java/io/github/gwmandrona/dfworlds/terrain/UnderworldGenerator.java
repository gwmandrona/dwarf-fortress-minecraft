package io.github.gwmandrona.dfworlds.terrain;

import com.mojang.serialization.MapCodec;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Util;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/** Puts the blocks of {@link UnderworldTerrain} into Minecraft chunks. What stands at the foot of an opened shaft is built later. */
final class UnderworldGenerator extends ChunkGenerator {
	static final MapCodec<UnderworldGenerator> CODEC =
		BiomeSource.CODEC.fieldOf("biome_source").xmap(UnderworldGenerator::new, generator -> generator.biomeSource);

	private volatile UnderworldTerrain terrain = new UnderworldTerrain(0);

	private UnderworldGenerator(BiomeSource biomes) {
		super(biomes);
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	/** Called with the world's seed before any chunk is made. Nothing of Minecraft's own is built down there. */
	@Override
	public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets, RandomState random, long seed) {
		terrain = new UnderworldTerrain(seed);
		return ChunkGeneratorStructureState.createForFlat(random, seed, getOrigin(random), biomeSource, Stream.empty());
	}

	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random,
			StructureManager structures, WorldGenRegion region, Set<Holder<Biome>> biomes) {
		return CompletableFuture.supplyAsync(() -> {
			fill(chunk);
			return chunk;
		}, Util.backgroundExecutor().forName("buildUnderworld"));
	}

	private void fill(ChunkAccess chunk) {
		int startX = chunk.getPos().getMinBlockX();
		int startZ = chunk.getPos().getMinBlockZ();
		Block[] blocks = new Block[UnderworldTerrain.HEIGHT];
		for (LevelChunkSection section : chunk.getSections()) {
			section.acquire();
		}
		try {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					terrain.fill(startX + x, startZ + z, blocks);
					for (int y = 0; y < blocks.length; y++) {
						if (blocks[y] != Block.AIR) {
							chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, DfChunkGenerator.stateOf(blocks[y]), false);
						}
					}
				}
			}
		} finally {
			for (LevelChunkSection section : chunk.getSections()) {
				section.release();
			}
		}
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
		Block[] blocks = new Block[UnderworldTerrain.HEIGHT];
		terrain.fill(x, z, blocks);
		NoiseColumn result = new NoiseColumn(level.getMinY(), level.getHeight());
		for (int y = 0; y < blocks.length; y++) {
			if (blocks[y] != Block.AIR && blocks[y] != Block.SOUL_FIRE) {
				result.setSolid(y);
			}
		}
		return result;
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
	}

	@Override
	public void addDebugScreenInfo(BiConsumer<String, String> facts, RandomState random, BlockPos feet, SamplerContext context) {
		facts.accept("Dwarf Fortress", "The underworld");
	}

	@Override
	public int getMinY() {
		return 0;
	}

	@Override
	public int getGenDepth() {
		return UnderworldTerrain.HEIGHT;
	}

	@Override
	public int getSeaLevel() {
		return 0;
	}
}
