package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.husbandry.Riding;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets trained animals carry a rider, as horses do. */
@Mixin(LivingEntity.class)
abstract class MountMixin {
	@Inject(method = "getRiddenInput", at = @At("HEAD"), cancellable = true)
	private void dfworlds$steer(Player rider, Vec3 own, CallbackInfoReturnable<Vec3> result) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (Riding.carries(self)) {
			result.setReturnValue(Riding.input(self, rider));
		}
	}

	@Inject(method = "getRiddenSpeed", at = @At("HEAD"), cancellable = true)
	private void dfworlds$run(Player rider, CallbackInfoReturnable<Float> result) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (Riding.carries(self)) {
			result.setReturnValue(Riding.speed(self));
		}
	}

	@Inject(method = "tickRidden", at = @At("HEAD"))
	private void dfworlds$turn(Player rider, Vec3 input, CallbackInfo info) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (Riding.carries(self)) {
			Riding.turn(self, rider);
		}
	}
}
