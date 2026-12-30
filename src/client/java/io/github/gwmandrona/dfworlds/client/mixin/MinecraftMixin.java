package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.ShipClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ships are made of blocks that Minecraft does not know of, so this asks them first. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@Shadow
	private int rightClickDelay;

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void dfworlds$useShip(CallbackInfo info) {
		if (!ShipClient.use((Minecraft) (Object) this)) return;
		rightClickDelay = 4;
		info.cancel();
	}

	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void dfworlds$strikeShip(CallbackInfoReturnable<Boolean> info) {
		if (ShipClient.strikes((Minecraft) (Object) this)) info.setReturnValue(false);
	}

	/** Nobody digs through the hull. */
	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
	private void dfworlds$digShip(boolean down, CallbackInfo info) {
		if (down && ShipClient.strikes((Minecraft) (Object) this)) info.cancel();
	}
}
