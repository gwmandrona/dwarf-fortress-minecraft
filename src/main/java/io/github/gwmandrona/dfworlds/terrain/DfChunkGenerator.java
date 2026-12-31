package io.github.gwmandrona.dfworlds.terrain;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import java.io.UncheckedIOException;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.NoiseColumn;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.SimpleBlockFeature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/** Puts the blocks of {@link DfTerrain} into Minecraft chunks. */
public final class DfChunkGenerator extends ChunkGenerator {
	/**
	 * The export's name is saved with the world, so a save keeps its land when newer exports appear. The world preset
	 * leaves it out, which picks the newest export at that moment, or a world of the mod if there is none. Whether the export had rock layers then is saved too, so
	 * that adding them later does not change the rock in half of the world.
	 */
	static final MapCodec<DfChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		RegistryOps.retrieveGetter(Registries.BIOME),
		Codec.STRING.optionalFieldOf("export", "").forGetter(generator -> generator.exportName),
		Codec.BOOL.optionalFieldOf("real_rock", false).forGetter(generator -> generator.realRock)
	).apply(i, DfChunkGenerator::create));

	/** In a world preset, this stands for a world that nobody has seen before. */
	private static final String ANY_NEW = "new";
	private static final BlockState[] STATES = new BlockState[Block.values().length];

	static {
		for (Block block : Block.values()) {
			BlockState state = BuiltInRegistries.BLOCK.getOptional(Identifier.parse(block.id))
				.orElseThrow(() -> new IllegalStateException("Minecraft has no block " + block.id)).defaultBlockState();
			// Leaves placed by the terrain are too far from Minecraft's idea of a tree, and would wither.
			STATES[block.ordinal()] = state.trySetValue(BlockStateProperties.PERSISTENT, true);
		}
	}

	private final String exportName;
	private final boolean realRock;

	private DfChunkGenerator(HolderGetter<Biome> biomes, String exportName, boolean realRock) {
		super(new DfBiomeSource(biomes, exportName, realRock), DfChunkGenerator::features);
		this.exportName = exportName;
		this.realRock = realRock;
	}

	private static DfChunkGenerator create(HolderGetter<Biome> biomes, String exportName, boolean realRock) {
		if (exportName.equals(ANY_NEW)) {
			return of(biomes, ExportLibrary.newName(ThreadLocalRandom.current().nextInt(Integer.MAX_VALUE)));
		}
		if (!exportName.isEmpty()) {
			return new DfChunkGenerator(biomes, exportName, realRock);
		}
		return of(biomes, DfWorldsMod.startingWorld());
	}

	/** The land of this export, for a new world. */
	public static DfChunkGenerator of(HolderGetter<Biome> biomes, String exportName) {
		return new DfChunkGenerator(biomes, exportName, DfWorldsMod.library().hasGeology(exportName));
	}

	/** Keeps a biome's plants and drops what the terrain already has its own version of: ores, lakes and springs. */
	private static BiomeGenerationSettings features(Holder<Biome> biome) {
		BiomeGenerationSettings.PlainBuilder kept = new BiomeGenerationSettings.PlainBuilder();
		var steps = biome.value().getGenerationSettings().features();
		for (int step = 0; step < steps.size(); step++) {
			if (step == GenerationStep.Decoration.LAKES.ordinal() || step == GenerationStep.Decoration.UNDERGROUND_ORES.ordinal()
				|| step == GenerationStep.Decoration.FLUID_SPRINGS.ordinal()) {
				continue;
			}
			for (Holder<PlacedFeature> feature : steps.get(step)) {
				kept.addFeature(step, feature);
			}
		}
		return kept.build();
	}

	public static BlockState stateOf(Block block) {
		return STATES[block.ordinal()];
	}

	/** The export this land is made from. Loads it the first time. */
	public ExportTerrain export() {
		return ExportTerrain.load(exportName, realRock);
	}

	/** One of the biomes that {@link DfTerrain} names. */
	public Holder<Biome> biome(String id) {
		return ((DfBiomeSource) biomeSource).biome(id);
	}

	public String exportName() {
		return exportName;
	}

	/** Why this land cannot be made, for the player to read, or an empty string if it can. Loads the export. */
	public String problem() {
		if (!DfWorldsMod.library().has(exportName)) {
			if (ExportLibrary.isNew(exportName)) {
				return "This world was made by another version of the mod, and the file dfworlds-world.bin that remembers it is missing from the saved game. Put it back from a copy, or play with the version of the mod that made it.";
			}
			return exportName.startsWith(ExportLibrary.BUILT_IN)
				? "This world was made from \"" + exportName.substring(ExportLibrary.BUILT_IN.length()) + "\", which comes with a newer version of the mod."
				: "This world was made from the Dwarf Fortress world \"" + exportName + "\", which is no longer in the folder "
					+ DfWorldsMod.library().folder() + ". Put it back under the same name to go on playing.";
		}
		try {
			export();
			return "";
		} catch (UncheckedIOException | IllegalStateException e) {
			DfWorldsMod.LOGGER.error("Could not load the land of a saved game", e);
			return e.getMessage();
		}
	}

	@Override
	protected MapCodec<? extends ChunkGenerator> codec() {
		return CODEC;
	}

	/** Villages and the like come from the export, so of Minecraft's own structures only strongholds remain, for the End. */
	@Override
	public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets, RandomState random, long seed) {
		return ChunkGeneratorStructureState.createForFlat(random, seed, getOrigin(random), biomeSource,
			sets.listElements().filter(set -> set.is(BuiltinStructureSets.STRONGHOLDS)).map(set -> (Holder<StructureSet>) set));
	}

	/** Players start beside a living town if there is one. */
	@Override
	public ChunkPos getOrigin(RandomState random) {
		int[] block = export().terrain().startingPoint(export().world());
		return ChunkPos.containing(new BlockPos(block[0], 0, block[1]));
	}

	@Override
	public int getSpawnHeight(LevelHeightAccessor level) {
		return level.getMinY() - 1;
	}

	@Override
	public CompletableFuture<ChunkAccess> buildTerrain(ChunkAccess chunk, Blender blender, RandomState random,
			StructureManager structures, WorldGenRegion region, Set<Holder<Biome>> biomes) {
		return CompletableFuture.supplyAsync(() -> {
			fill(chunk);
			ChunkDecorator.Registered.decorate(chunk, export().world(), export().terrain());
			return chunk;
		}, Util.backgroundExecutor().forName("buildTerrain"));
	}

	/** Growth may not replace what a decorator built, or block the way to it. */
	public boolean keepsOut(BlockPos pos, BlockState state) {
		return ChunkDecorator.Registered.reserve(pos, state, export().world(), export().terrain());
	}

	/** Grass and flowers are single blocks, and may grow anywhere that {@link #keepsOut} allows. */
	public boolean mayStart(Feature feature, BlockPos pos) {
		return feature instanceof SimpleBlockFeature || !ChunkDecorator.Registered.stayClear(pos, export().world(), export().terrain());
	}

	private void fill(ChunkAccess chunk) {
		DfTerrain terrain = export().terrain();
		int minY = Math.max(chunk.getMinY(), DfTerrain.MIN_Y);
		int maxY = Math.min(chunk.getMaxY(), DfTerrain.MAX_Y - 1);
		int startX = chunk.getPos().getMinBlockX();
		int startZ = chunk.getPos().getMinBlockZ();
		Block[] blocks = new Block[DfTerrain.MAX_Y - DfTerrain.MIN_Y];
		int[] water = new int[256];
		for (LevelChunkSection section : chunk.getSections()) {
			section.acquire();
		}
		try {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					Column column = terrain.column(startX + x, startZ + z);
					terrain.fill(startX + x, startZ + z, column, blocks);
					water[z * 16 + x] = column.feature() == Column.Feature.RIVER ? column.waterY() : Column.DRY;
					int top = Math.min(maxY, terrain.highestBlock(column));
					for (int y = minY; y <= top; y++) {
						Block block = blocks[y - DfTerrain.MIN_Y];
						if (block != Block.AIR) {
							chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, STATES[block.ordinal()], false);
						}
					}
				}
			}
		} finally {
			for (LevelChunkSection section : chunk.getSections()) {
				section.release();
			}
		}
		// Where a river steps down, let the water start to flow once the chunk is live.
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int i = 0; i < 256; i++) {
			int x = i & 15;
			int z = i >> 4;
			boolean steps = water[i] != Column.DRY && (x > 0 && lower(water[i - 1], water[i]) || x < 15 && lower(water[i + 1], water[i])
				|| z > 0 && lower(water[i - 16], water[i]) || z < 15 && lower(water[i + 16], water[i]));
			if (steps) {
				chunk.markPosForPostProcessing(pos.set(startX + x, water[i], startZ + z));
			}
		}
	}

	private static boolean lower(int neighbour, int level) {
		return neighbour != Column.DRY && neighbour < level;
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
		DfTerrain terrain = export().terrain();
		Column column = terrain.column(x, z);
		Block[] blocks = new Block[DfTerrain.MAX_Y - DfTerrain.MIN_Y];
		terrain.fill(x, z, column, blocks);
		NoiseColumn result = new NoiseColumn(level.getMinY(), level.getHeight());
		for (int y = Math.max(level.getMinY(), DfTerrain.MIN_Y); y <= Math.min(level.getMaxY(), column.surfaceY()); y++) {
			Block block = blocks[y - DfTerrain.MIN_Y];
			if (block == Block.WATER || block == Block.LAVA) {
				result.setFluid(y, STATES[block.ordinal()]);
			} else if (block != Block.AIR) {
				result.setSolid(y);
			}
		}
		return result;
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
		ChunkPos centre = region.getCenter();
		WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(region.getSeed()));
		random.setDecorationSeed(region.getSeed(), centre.getMinBlockX(), centre.getMinBlockZ());
		NaturalSpawner.spawnMobsForChunkGeneration(region, centre.getWorldPosition().atY(region.getMaxY()), centre, random);
	}

	@Override
	public void addDebugScreenInfo(BiConsumer<String, String> facts, RandomState random, BlockPos feet, SamplerContext context) {
		facts.accept("Dwarf Fortress", export().terrain().describe(export().world(), feet.getX(), feet.getZ()));
	}

	@Override
	public int getMinY() {
		return DfTerrain.MIN_Y;
	}

	@Override
	public int getGenDepth() {
		return DfTerrain.MAX_Y - DfTerrain.MIN_Y;
	}

	@Override
	public int getSeaLevel() {
		return DfTerrain.SEA_LEVEL + 1;
	}
}
