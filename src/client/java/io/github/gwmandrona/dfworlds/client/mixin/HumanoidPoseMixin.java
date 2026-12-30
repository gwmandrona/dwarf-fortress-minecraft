package io.github.gwmandrona.dfworlds.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.gwmandrona.dfworlds.ship.Ship;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** On a ship, everyone stands and walks, and nobody sits. */
@Mixin(HumanoidMobRenderer.class)
abstract class HumanoidPoseMixin {
	@WrapOperation(method = "extractHumanoidRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isPassenger()Z"))
	private static boolean dfworlds$stands(LivingEntity entity, Operation<Boolean> rides) { return !(entity.getVehicle() instanceof Ship) && rides.call(entity); }
}
