package io.github.gwmandrona.dfworlds.client.mixin;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whatever dies turns red. A body that stays for a hunter gets its own color back. */
@Mixin(LivingEntityRenderer.class)
abstract class BodyLookMixin {
	private static final int FALLEN = 24;

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
	private void dfworlds$paleBody(LivingEntity entity, LivingEntityRenderState state, float part, CallbackInfo info) {
		if (entity.deathTime > FALLEN) state.hasRedOverlay = false;
	}
}
