package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.ClientSeason;
import io.github.gwmandrona.dfworlds.season.Seasons;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Biome.class)
abstract class GrassColorMixin {
	@Inject(method = "getGrassColor", at = @At("RETURN"), cancellable = true)
	private void dfworlds$followTheSeason(double x, double z, CallbackInfoReturnable<Integer> info) {
		if (ClientSeason.season() != null && Seasons.hasWinter((Biome) (Object) this)) info.setReturnValue(ClientSeason.grass(info.getReturnValue()));
	}
}
