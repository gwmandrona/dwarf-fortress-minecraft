package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.society.Alarm;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.VillagerPanicTrigger;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VillagerPanicTrigger.class)
abstract class VillagerPanicTriggerMixin {
	/** Nobody runs in circles. What they do instead is in {@link Alarm}. */
	@Inject(method = "start(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/npc/villager/Villager;J)V", at = @At("HEAD"), cancellable = true)
	private void dfworlds$keepCalm(ServerLevel level, Villager villager, long time, CallbackInfo info) {
		if (Alarm.covers(villager)) info.cancel();
	}
}
