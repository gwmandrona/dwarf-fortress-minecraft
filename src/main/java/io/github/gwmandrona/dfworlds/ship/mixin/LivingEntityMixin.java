package io.github.gwmandrona.dfworlds.ship.mixin;

import io.github.gwmandrona.dfworlds.ship.Ship;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whoever walks about on a ship moves their legs, though Minecraft takes them for a passenger. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@Shadow
	protected abstract void updateWalkAnimation(float distance);

	@Inject(method = "calculateEntityAnimation", at = @At("HEAD"), cancellable = true)
	private void dfworlds$walkOnDeck(boolean useY, CallbackInfo info) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!(self.getVehicle() instanceof Ship ship) || !self.isAlive()) return;
		updateWalkAnimation(ship.strideOf(self));
		info.cancel();
	}
}
