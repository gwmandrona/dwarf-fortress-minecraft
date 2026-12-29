package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.civic.CivicModule;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.husbandry.Riding;
import io.github.gwmandrona.dfworlds.society.Routines;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
abstract class MobMixin {
	/** Minecraft lets a player steer only what it has a saddle for. */
	@Inject(method = "getControllingPassenger", at = @At("HEAD"), cancellable = true)
	private void dfworlds$steer(CallbackInfoReturnable<LivingEntity> result) {
		Mob self = (Mob) (Object) this;
		if (self.getFirstPassenger() instanceof Player rider && Riding.carries(self)) {
			result.setReturnValue(rider);
		}
	}

	/** By now goals, paths and a villager's routine have all had their say. */
	@Inject(method = "serverAiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/control/MoveControl;tick()V"))
	private void dfworlds$listen(CallbackInfo info) {
		// Whoever talks to a player stands still, wherever they were going.
		Routines.guide((Mob) (Object) this);
		StoryModule.guide((Mob) (Object) this);
		CivicModule.guide((Mob) (Object) this);
		Listening.holdStill((Mob) (Object) this);
	}
}
