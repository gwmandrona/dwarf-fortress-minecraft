package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.piglin.Piglin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Piglin.class)
abstract class PiglinMixin {
	/** Kobolds have goals of their own, which a piglin's brain would fight with. */
	@Inject(method = "customServerAiStep", at = @At("HEAD"), cancellable = true)
	private void dfworlds$skipPiglinBrain(ServerLevel level, CallbackInfo info) {
		if (MobRoles.of((LivingEntity) (Object) this) == Role.KOBOLD) {
			info.cancel();
		}
	}
}
