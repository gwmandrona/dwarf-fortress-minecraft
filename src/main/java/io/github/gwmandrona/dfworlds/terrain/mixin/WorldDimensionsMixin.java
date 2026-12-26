package io.github.gwmandrona.dfworlds.terrain.mixin;

import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Minecraft calls every world with land that is not its own experimental, and warns about it when the world is made and
 * each time it is opened. That warning is meant for data packs, and says nothing useful here.
 */
@Mixin(WorldDimensions.class)
abstract class WorldDimensionsMixin {
	@Inject(method = "isStableOverworld", at = @At("HEAD"), cancellable = true)
	private static void dfworlds$knowOurLand(LevelStem dimension, CallbackInfoReturnable<Boolean> info) {
		if (dimension.generator() instanceof DfChunkGenerator) {
			info.setReturnValue(true);
		}
	}
}
