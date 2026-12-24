package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.TribeSkins;
import io.github.gwmandrona.dfworlds.creature.CavernBodies;
import net.minecraft.client.renderer.entity.IllagerRenderer;
import net.minecraft.client.renderer.entity.state.IllagerRenderState;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The animal peoples have the bodies of illagers, so this notes which people someone belongs to. */
@Mixin(IllagerRenderer.class)
abstract class IllagerRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/monster/illager/AbstractIllager;Lnet/minecraft/client/renderer/entity/state/IllagerRenderState;F)V", at = @At("TAIL"))
	private void dfworlds$notePeople(AbstractIllager illager, IllagerRenderState state, float partialTick, CallbackInfo info) {
		TribeSkins.remember(state, CavernBodies.peopleOf(illager));
	}
}
