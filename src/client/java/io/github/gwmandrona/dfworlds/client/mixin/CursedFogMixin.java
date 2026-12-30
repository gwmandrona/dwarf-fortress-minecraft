package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.CursedSky;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
abstract class CursedFogMixin {
	@Inject(method = "setupFog", at = @At("RETURN"))
	private void dfworlds$thicken(CallbackInfoReturnable<FogData> info) { CursedSky.haze(info.getReturnValue()); }
}
