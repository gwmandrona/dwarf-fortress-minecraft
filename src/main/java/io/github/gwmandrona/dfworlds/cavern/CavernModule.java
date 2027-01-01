package io.github.gwmandrona.dfworlds.cavern;

import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biomes;

/** What lives in the three cavern layers: beasts, animal peoples and crops. */
public final class CavernModule {
	private CavernModule() {
	}

	/** Called before anything asks for a block of the terrain. */
	public static void initBlocks() {
		CavernPlants.init();
	}

	/** Called once when the mod starts. */
	public static void init() {
		CavernLife.init();
		Tribes.init();
		CavernCommands.init();
	}

	/** True where the creatures of the caverns take the place of Minecraft's own monsters. */
	public static boolean replacesMonsters(ServerLevel level, MobCategory category, BlockPos pos) {
		if (category != MobCategory.MONSTER || !ExportTerrain.isExport(level) || !level.getGameRules().get(WorldSettings.CAVERN_CREATURES)) {
			return false;
		}
		var biome = level.getBiome(pos);
		// Common caves have the same biomes, but no such creatures.
		return (biome.is(Biomes.LUSH_CAVES) || biome.is(Biomes.DRIPSTONE_CAVES)) && isCavern(level, pos);
	}

	/** True in one of the three great caverns, for a place whose biome could be one's. */
	public static boolean isCavern(ServerLevel level, BlockPos pos) {
		return ExportTerrain.of(level).map(ExportTerrain::terrain).filter(terrain -> terrain.isFirstLand() || layerAt(terrain, pos) >= 0).isPresent();
	}

	/** The layer a block is in, or -1. */
	static int layerAt(DfTerrain terrain, BlockPos pos) {
		return terrain.cavernLayerAt(pos.getX(), pos.getY(), pos.getZ());
	}
}
