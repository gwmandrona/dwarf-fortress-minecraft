package io.github.gwmandrona.dfworlds.ship.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.gwmandrona.dfworlds.ship.Ship;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
abstract class PlayerMixin {
	/** On a ship, sneaking is only sneaking. One leaves over the side. */
	@Inject(method = "wantsToStopRiding", at = @At("HEAD"), cancellable = true)
	private void dfworlds$stay(CallbackInfoReturnable<Boolean> info) {
		if (((Player) (Object) this).getVehicle() instanceof Ship) info.setReturnValue(false);
	}

	/** Nobody picks up what lies at the other end of the ship. */
	@WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;minmax(Lnet/minecraft/world/phys/AABB;)Lnet/minecraft/world/phys/AABB;"))
	private AABB dfworlds$reach(AABB own, AABB vehicle, Operation<AABB> join) {
		return ((Player) (Object) this).getVehicle() instanceof Ship ? own : join.call(own, vehicle);
	}
}
