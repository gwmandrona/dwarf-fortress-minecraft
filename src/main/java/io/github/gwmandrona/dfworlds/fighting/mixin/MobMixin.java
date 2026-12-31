package io.github.gwmandrona.dfworlds.fighting.mixin;

import io.github.gwmandrona.dfworlds.fighting.Combatants;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
abstract class MobMixin {
	/** Whoever staggers cannot strike, and whoever is about to use a move does nothing else. */
	@Inject(method = "doHurtTarget", at = @At("HEAD"), cancellable = true)
	private void dfworlds$stagger(ServerLevel level, Entity target, CallbackInfoReturnable<Boolean> result) {
		if (Combatants.cannotStrike((Mob) (Object) this)) {
			result.setReturnValue(false);
		}
	}

	/** Nobody can go for somebody they have lost sight of. */
	@Inject(method = "setTarget", at = @At("HEAD"), cancellable = true)
	private void dfworlds$lose(LivingEntity target, CallbackInfo info) {
		if (target != null && Combatants.isHidden(target)) {
			info.cancel();
		}
	}
}
