package io.github.gwmandrona.dfworlds.terrain;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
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
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** Puts the blocks of {@link DfTerrain} into Minecraft chunks. */
public final class DfChunkGenerator extends ChunkGenerator {
	/**
	 * The export's name is saved with the world, so a save keeps its land when newer exports appear. The world preset
	 * leaves it out, which picks the newest export at that moment, or a world that nobody has seen before if there is none. Whether the export had rock layers then is saved too, so
	 * that adding them later does not change the rock in half of the world. So is the way that land was made then: saves
	 * from before there was more than one do not say, and mean {@link DfTerrain#FIRST_LAND}.
	 */
	static final MapCodec<DfChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		RegistryOps.retrieveGetter(Registries.BIOME),
		Codec.STRING.optionalFieldOf("export", "").forGetter(generator -> generator.exportName),
		Codec.BOOL.optionalFieldOf("real_rock", false).forGetter(generator -> generator.realRock),
		Codec.INT.optionalFieldOf("land", DfTerrain.FIRST_LAND).forGetter(generator -> generator.land)
	).apply(i, DfChunkGenerator::create));

	/** In a world preset, this stands for a world that nobody has seen before. */
	private static final String ANY_NEW = "new";
	private static final BlockState[] STATES = new BlockState[Block.values().length];

	static {
		for (Block block : Block.values()) {
			BlockState state = BuiltInRegistries.BLOCK.getOptional(Identifier.parse(block.id))
				.orElseThrow(() -> new IllegalStateException("Minecraft has no block " + block.id)).defaultBlockState();
			// Water that comes down: the topmost block of a fall slopes, and the others are full.
			if (block == Block.WATERFALL_TOP) state = state.setValue(BlockStateProperties.LEVEL, 1);
			if (block == Block.WATERFALL) state = state.setValue(BlockStateProperties.LEVEL, 8);
			// Leaves placed by the terrain are too far from Minecraft's idea of a tree, and would wither.
			STATES[block.ordinal()] = state.trySetValue(BlockStateProperties.PERSISTENT, true);
		}
	}

	private final String exportName;
	private final boolean realRock;
	private final int land;

	private DfChunkGenerator(HolderGetter<Biome> biomes, String exportName, boolean realRock, int land) {
		super(new DfBiomeSource(biomes, exportName, realRock, land), Util.memoize(biome -> features(biome, land)));
		this.exportName = exportName;
		this.realRock = realRock;
		this.land = land;
	}

	private static DfChunkGenerator create(HolderGetter<Biome> biomes, String exportName, boolean realRock, int land) {
		if (exportName.equals(ANY_NEW)) {
			return of(biomes, ExportLibrary.another());
		}
		if (!exportName.isEmpty()) {
			return new DfChunkGenerator(biomes, exportName, realRock, land);
		}
		return of(biomes, DfWorldsMod.startingWorld());
	}

	/** The land of this export, for a new world. */
	public static DfChunkGenerator of(HolderGetter<Biome> biomes, String exportName) {
		return new DfChunkGenerator(biomes, exportName, DfWorldsMod.library().hasGeology(exportName), DfTerrain.NEWEST_LAND);
	}

	/**
	 * Keeps a biome's plants and drops what the terrain already has its own version of: ores and layers of rock. The first
	 * land also went without lakes, springs and patches of clay and gravel.
	 */
	private static BiomeGenerationSettings features(Holder<Biome> biome, int land) {
		BiomeGenerationSettings.PlainBuilder kept = new BiomeGenerationSettings.PlainBuilder();
		var steps = biome.value().getGenerationSettings().features();
		for (int step = 0; step < steps.size(); step++) {
			boolean ores = step == GenerationStep.Decoration.UNDERGROUND_ORES.ordinal();
			if (land == DfTerrain.FIRST_LAND && (ores || step == GenerationStep.Decoration.LAKES.ordinal() || step == GenerationStep.Decoration.FLUID_SPRINGS.ordinal())) {
				continue;
			}
			for (Holder<PlacedFeature> feature : steps.get(step)) {
				if (!ores || feature.unwrapKey().map(key -> key.identifier().getPath()).filter(DfChunkGenerator::isSoil).isPresent()) kept.addFeature(step, feature);
			}
		}
		return kept.build();
	}

	/** Minecraft counts these among its ores. */
	private static boolean isSoil(String feature) {
		return feature.startsWith("disk_") || feature.equals("ore_dirt") || feature.equals("ore_gravel") || feature.equals("ore_clay") || feature.equals("underwater_magma");
	}

	public static BlockState stateOf(Block block) {
		return STATES[block.ordinal()];
	}

	/** The export this land is made from. Loads it the first time. */
	public ExportTerrain export() {
		return ExportTerrain.load(exportName, realRock, land);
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

	/** What stands in the wilds. Villages, outposts and mansions are missing: the history of the world has its own peoples and bandits. */
	private static final Set<ResourceKey<StructureSet>> WILD = Set.of(BuiltinStructureSets.STRONGHOLDS, BuiltinStructureSets.MINESHAFTS, BuiltinStructureSets.ANCIENT_CITIES,
		BuiltinStructureSets.TRIAL_CHAMBERS, BuiltinStructureSets.TRAIL_RUINS, BuiltinStructureSets.OCEAN_MONUMENTS, BuiltinStructureSets.OCEAN_RUINS, BuiltinStructureSets.SHIPWRECKS,
		BuiltinStructureSets.BURIED_TREASURES, BuiltinStructureSets.RUINED_PORTALS, BuiltinStructureSets.DESERT_PYRAMIDS, BuiltinStructureSets.JUNGLE_TEMPLES,
		BuiltinStructureSets.IGLOOS, BuiltinStructureSets.SWAMP_HUTS, BuiltinStructureSets.ABANDONED_CAMP);

	/** The first land has only strongholds of Minecraft's own structures, for the End. */
	@Override
	public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets, RandomState random, long seed) {
		return ChunkGeneratorStructureState.createForFlat(random, seed, getOrigin(random), biomeSource,
			sets.listElements().filter(set -> land == DfTerrain.FIRST_LAND ? set.is(BuiltinStructureSets.STRONGHOLDS) : WILD.contains(set.key())).map(set -> (Holder<StructureSet>) set));
	}

	/** Nothing of Minecraft's own may stand where somebody lives, or across a road. */
	@Override
	public CompletableFuture<ChunkAccess> createStructures(HolderGetter.Provider registries, ChunkGeneratorStructureState state, StructureManager structures,
			ChunkAccess chunk, StructureTemplateManager templates, ResourceKey<Level> level) {
		CompletableFuture<ChunkAccess> made = super.createStructures(registries, state, structures, chunk, templates, level);
		return land == DfTerrain.FIRST_LAND ? made : made.thenApply(done -> {
			var starts = new HashMap<>(done.getAllStarts());
			if (starts.entrySet().removeIf(start -> !(start.getKey() instanceof StrongholdStructure) && isInTheWay(start.getValue().getBoundingBox()))) done.setAllStarts(starts);
			return done;
		});
	}

	private boolean isInTheWay(BoundingBox box) {
		DfTerrain terrain = export().terrain();
		for (int z = box.minZ() - 8; z <= box.maxZ() + 20; z += 12) {
			for (int x = box.minX() - 8; x <= box.maxX() + 20; x += 12) {
				if (terrain.wildness(x, z) == 0 && (terrain.isSettled(x, z) || box.maxY() > terrain.column(x, z).groundY() - 8)) return true;
			}
		}
		return false;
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
			try {
				fill(chunk, land == DfTerrain.FIRST_LAND ? null : new Finish(export().terrain(), chunk, random, structures, region, biomes));
				ChunkDecorator.Registered.decorate(chunk, export().world(), export().terrain());
			} catch (RuntimeException e) {
				// Minecraft only says that a neighbour is missing.
				DfWorldsMod.LOGGER.error("Could not make the land at {}", chunk.getPos(), e);
				throw e;
			}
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

	private void fill(ChunkAccess chunk, Finish finish) {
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
					if (finish != null) finish.hollow(x, z, column, blocks);
					water[z * 16 + x] = finish == null && column.feature() == Column.Feature.RIVER ? column.waterY() : Column.DRY;
					int top = Math.min(maxY, terrain.highestBlock(column));
					for (int y = minY; y <= top; y++) {
						Block block = blocks[y - DfTerrain.MIN_Y];
						if (block != Block.AIR) {
							chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, STATES[block.ordinal()], false);
						}
					}
					if (finish != null) {
						finish.paint(x, z, column, blocks);
						finish.freeze(x, z, column);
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
			if (block == Block.WATER || block == Block.LAVA || block == Block.WATERFALL || block == Block.WATERFALL_TOP) {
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
