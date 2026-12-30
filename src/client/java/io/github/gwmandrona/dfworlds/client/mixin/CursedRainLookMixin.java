package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.CursedSky;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(WeatherEffectRenderer.class)
abstract class CursedRainLookMixin {
	/** The first texture that is asked for is the rain, the second is the snow. */
	@ModifyArg(method = "prepare", at = @At(value = "INVOKE", ordinal = 0, target = "Lnet/minecraft/client/renderer/texture/TextureManager;getTexture(Lnet/minecraft/resources/Identifier;)Lnet/minecraft/client/renderer/texture/TextureHandle;"))
	private Identifier dfworlds$grayRain(Identifier usual) { return CursedSky.rain() > 0 ? CursedSky.RAIN : usual; }

	@ModifyArg(method = "prepareInstances", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexConsumer;setColor(I)Lcom/mojang/blaze3d/vertex/VertexConsumer;"))
	private int dfworlds$tintRain(int color) { return CursedSky.tint(color); }
}
