package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Dread;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.sensing.VillagerHostilesSensor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(VillagerHostilesSensor.class)
abstract class VillagerHostilesSensorMixin {
	/** Townspeople know their own guards from raiders, although both may have the same body. */
	@Inject(method = "isMatchingEntity", at = @At("HEAD"), cancellable = true)
	private void dfworlds$knowFriends(ServerLevel level, LivingEntity body, LivingEntity mob, CallbackInfoReturnable<Boolean> result) {
		if (CreatureModule.isDfLevel(level)) result.setReturnValue(Dread.frightens(body, mob));
	}
}
