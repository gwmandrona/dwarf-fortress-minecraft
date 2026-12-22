package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	/** Skilled ambushers are noticed from a shorter distance while they sneak. */
	@Inject(method = "getVisibilityPercent", at = @At("RETURN"), cancellable = true)
	private void dfworlds$hideAmbusher(ServerLevel level, Entity watcher, CallbackInfoReturnable<Double> result) {
		if ((Object) this instanceof ServerPlayer player) {
			result.setReturnValue(result.getReturnValue() * PlayerSkills.visibility(player));
		}
	}
}
