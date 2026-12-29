package io.github.gwmandrona.dfworlds.terrain.mixin;

import io.github.gwmandrona.dfworlds.cavern.CavernModule;
import io.github.gwmandrona.dfworlds.wilds.Game;
import io.github.gwmandrona.dfworlds.story.Property;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The caverns have creatures of their own, so Minecraft's monsters stay out of them. Where animals are scarce, few new ones come. Nothing haunts the homes of players. */
@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnerMixin {
	@Inject(method = "mobsAt", at = @At("HEAD"), cancellable = true)
	private static void dfworlds$leaveCavernsAlone(ServerLevel level, StructureManager structures, ChunkGenerator generator, MobCategory category, BlockPos pos,
			CallbackInfoReturnable<WeightedList<MobSpawnSettings.SpawnerData>> result) {
		if (CavernModule.replacesMonsters(level, category, pos) || category == MobCategory.CREATURE && Game.isMissing(level, pos)
				|| category == MobCategory.MONSTER && Property.isOwned(level, pos)) {
			result.setReturnValue(MobSpawnSettings.EMPTY_MOB_LIST);
		}
	}
}
