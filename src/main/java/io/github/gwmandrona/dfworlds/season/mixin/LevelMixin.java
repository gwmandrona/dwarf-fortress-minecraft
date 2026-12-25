package io.github.gwmandrona.dfworlds.season.mixin;

import io.github.gwmandrona.dfworlds.season.Seasons;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class LevelMixin {
	/** So that nobody gets wet from snow, and no fire goes out. */
	@Inject(method = "precipitationAt", at = @At("RETURN"), cancellable = true)
	private void dfworlds$snowInWinter(BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> info) {
		if ((Object) this instanceof ServerLevel level && info.getReturnValue() == Biome.Precipitation.RAIN) {
			info.setReturnValue(Seasons.precipitation(level, pos, info.getReturnValue()));
		}
	}
}
