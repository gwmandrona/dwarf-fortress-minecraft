package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.ClientSeason;
import io.github.gwmandrona.dfworlds.season.Seasons;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
abstract class SnowingMixin {
	/** What is drawn when it rains. */
	@Inject(method = "getPrecipitationAt", at = @At("RETURN"), cancellable = true)
	private void dfworlds$snowInWinter(BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> info) {
		if (info.getReturnValue() == Biome.Precipitation.RAIN && ClientSeason.isWinter() && Seasons.hasWinter(((ClientLevel) (Object) this).getBiome(pos))) {
			info.setReturnValue(Biome.Precipitation.SNOW);
		}
	}
}
