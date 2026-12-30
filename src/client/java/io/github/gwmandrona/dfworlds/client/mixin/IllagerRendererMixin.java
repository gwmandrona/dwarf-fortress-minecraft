package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.TribeSkins;
import io.github.gwmandrona.dfworlds.creature.CavernBodies;
import io.github.gwmandrona.dfworlds.ship.Ship;
import net.minecraft.client.renderer.entity.IllagerRenderer;
import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The animal peoples have the bodies of illagers, so this notes which people someone belongs to. On a ship, nobody sits. */
@Mixin(IllagerRenderer.class)
abstract class IllagerRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/monster/illager/AbstractIllager;Lnet/minecraft/client/renderer/entity/state/IllagerRenderState;F)V", at = @At("TAIL"))
	private void dfworlds$notePeople(AbstractIllager illager, IllagerRenderState state, float partialTick, CallbackInfo info) {
		TribeSkins.remember(state, CavernBodies.peopleOf(illager));
		if (illager.getVehicle() instanceof Ship) state.isRiding = false;
	}
}
