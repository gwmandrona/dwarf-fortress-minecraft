package io.github.gwmandrona.dfworlds.test;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import io.github.gwmandrona.dfworlds.model.Coord;
import io.github.gwmandrona.dfworlds.model.WorldTile;
import io.github.gwmandrona.dfworlds.terrain.Column;
import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import java.util.Set;
import java.util.TreeSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdStructure;

/** Generates real chunks of the sample world, in a dimension that only the tests have. */
public class TerrainGameTest {
	private static ServerLevel level(GameTestHelper helper) {
		ServerLevel level = helper.getLevel().getServer().getLevel(
			ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath("dfworlds-test", "export")));
		check(level != null, "the test dimension is missing");
		return level;
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	@GameTest(maxTicks = 1200)
	public void chunksFollowTheExport(GameTestHelper helper) {
		ServerLevel level = level(helper);
		ExportTerrain export = ExportTerrain.of(level).orElseThrow();
		DfTerrain terrain = export.terrain();
		int ocean = 0;
		int land = 0;
		int river = 0;
		int mountain = 0;
		int volcano = 0;
		for (WorldTile tile : export.world().tiles()) {
			boolean chosen = tile.peak() == WorldTile.Peak.VOLCANO || tile.biome().isOcean() && ocean < 2
				|| tile.riverDirs() != 0 && river < 3 || tile.elevation() >= 150 && mountain < 3
				|| tile.elevation() > 105 && tile.elevation() < 140 && land < 3;
			if (!chosen) {
				continue;
			}
			int[] centre = terrain.centreOf(new Coord(tile.x(), tile.y()));
			Column column = terrain.column(centre[0], centre[1]);
			LevelChunk chunk = level.getChunk(centre[0] >> 4, centre[1] >> 4);
			BlockPos top = new BlockPos(centre[0], column.groundY(), centre[1]);
			if (tile.biome().isOcean()) {
				ocean++;
				BlockState surface = chunk.getBlockState(top.atY(DfTerrain.SEA_LEVEL));
				check(surface.is(Blocks.WATER) || surface.is(Blocks.ICE), "no sea at " + top + " but " + surface);
			} else {
				land++;
				check(!chunk.getBlockState(top).isAir() || column.feature() == Column.Feature.LAND, "no ground at " + top);
			}
			river += tile.riverDirs() != 0 ? 1 : 0;
			mountain += tile.elevation() >= 150 ? 1 : 0;
			if (tile.peak() == WorldTile.Peak.VOLCANO) {
				volcano++;
				check(chunk.getBlockState(top).is(Blocks.LAVA), "no lava in the volcano at " + top);
			}
			check(chunk.getBlockState(top.atY(DfTerrain.MIN_Y)).is(Blocks.BEDROCK), "no bedrock under " + top);
			String expected = column.biome();
			String actual = level.getUncachedBiome(centre[0], column.surfaceY(), centre[1]).unwrapKey().orElseThrow()
				.identifier().toString();
			// Biomes are stored in 4 block cubes, so a column on a border may differ from its cube.
			if (!expected.equals(actual)) {
				check(terrain.column((centre[0] >> 2 << 2) + 2, (centre[1] >> 2 << 2) + 2).biome().equals(actual),
					"biome " + actual + " instead of " + expected + " at " + top);
			}
		}
		check(ocean > 0 && land > 0 && river > 0 && mountain > 0 && volcano > 0, "the sample world lacks a kind of tile");
		helper.succeed();
	}

	@GameTest
	public void presetRemembersItsExport(GameTestHelper helper) {
		var registries = helper.getLevel().registryAccess();
		WorldPreset preset = registries.lookupOrThrow(Registries.WORLD_PRESET)
			.getOrThrow(ResourceKey.create(Registries.WORLD_PRESET, Identifier.parse("dfworlds:dwarf_fortress"))).value();
		ChunkGenerator generator = preset.overworld().orElseThrow().generator();
		check(generator instanceof DfChunkGenerator, "the preset does not use the export");
		var saved = ChunkGenerator.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, registries), generator).getOrThrow();
		check(saved.getAsJsonObject().get("export").getAsString().equals(((DfChunkGenerator) generator).exportName()),
			"the export name is not saved: " + saved);
		helper.succeed();
	}

	/** Otherwise adding rock layers to an export later would change the rock in half of a save. */
	@GameTest
	public void savesRememberWhichRockTheyUse(GameTestHelper helper) {
		var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
		for (boolean realRock : new boolean[] {false, true}) {
			JsonObject settings = new JsonObject();
			settings.addProperty("type", "dfworlds:export");
			settings.addProperty("export", "sample");
			if (realRock) {
				settings.addProperty("real_rock", true);
			}
			ChunkGenerator generator = ChunkGenerator.CODEC.parse(ops, settings).getOrThrow();
			var saved = ChunkGenerator.CODEC.encodeStart(ops, generator).getOrThrow();
			check(saved.equals(settings), saved + " instead of " + settings);
		}
		helper.succeed();
	}

	/** Saves from before the land had versions must keep the land that they have. */
	@GameTest
	public void savesRememberWhichLandTheyHave(GameTestHelper helper) {
		var ops = RegistryOps.create(JsonOps.INSTANCE, helper.getLevel().registryAccess());
		for (int land = DfTerrain.FIRST_LAND; land <= DfTerrain.NEWEST_LAND; land++) {
			JsonObject settings = new JsonObject();
			settings.addProperty("type", "dfworlds:export");
			settings.addProperty("export", "sample");
			if (land != DfTerrain.FIRST_LAND) {
				settings.addProperty("land", land);
			}
			ChunkGenerator generator = ChunkGenerator.CODEC.parse(ops, settings).getOrThrow();
			check(((DfChunkGenerator) generator).export().terrain().isFirstLand() == (land == DfTerrain.FIRST_LAND), "land " + land + " is not used");
			var saved = ChunkGenerator.CODEC.encodeStart(ops, generator).getOrThrow();
			check(saved.equals(settings), saved + " instead of " + settings);
		}
		helper.succeed();
	}

	/** Mineshafts, ruined portals and the like, but never in a town. */
	@GameTest(maxTicks = 1200)
	public void oldPlacesStandAwayFromTowns(GameTestHelper helper) {
		ServerLevel level = level(helper);
		DfTerrain terrain = ExportTerrain.of(level).orElseThrow().terrain();
		Set<String> kinds = new TreeSet<>();
		// The test server makes no structures by itself, so this asks the generator for them.
		var generator = level.getChunkSource().getGenerator();
		var registries = level.registryAccess();
		var state = level.getChunkSource().getGeneratorState();
		var containers = PalettedContainerFactory.create(registries);
		for (int z = -36; z < 36; z++) {
			for (int x = -36; x < 36; x++) {
				var chunk = new ProtoChunk(new ChunkPos(x, z), UpgradeData.EMPTY, level, containers, null);
				var made = generator.createStructures(registries, state, level.structureManager(), chunk, level.getServer().getStructureTemplateManager(), level.dimension()).join();
				for (var start : made.getAllStarts().entrySet()) {
					var box = start.getValue().getBoundingBox();
					kinds.add(start.getKey().getClass().getSimpleName());
					check(start.getKey() instanceof StrongholdStructure || !terrain.isSettled(box.getCenter().getX(), box.getCenter().getZ()),
						start.getKey() + " stands in a town at " + box);
				}
			}
		}
		check(kinds.size() > 2, "only these old places: " + kinds);
		helper.succeed();
	}

	@GameTest
	public void ordinaryLevelsAreNotExports(GameTestHelper helper) {
		check(!ExportTerrain.isExport(helper.getLevel()), "the flat test level counts as an export");
		check(ExportTerrain.isExport(level(helper)), "the export level does not count as one");
		helper.succeed();
	}
}
