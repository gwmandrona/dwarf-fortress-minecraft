package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.ShipClient;
import net.minecraft.client.Camera;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In the hold of a ship, one is below the surface of the sea, but not in it. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow
	private Vec3 position;

	@Inject(method = "calculateFogType", at = @At("RETURN"), cancellable = true)
	private void dfworlds$dryHold(CallbackInfoReturnable<FogType> info) {
		if (info.getReturnValue() == FogType.WATER && ShipClient.isDry(position)) info.setReturnValue(FogType.NONE);
	}
}
