package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.society.Routines;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
abstract class MobMixin {
	/** By now goals, paths and a villager's routine have all had their say. */
	@Inject(method = "serverAiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/control/MoveControl;tick()V"))
	private void dfworlds$listen(CallbackInfo info) {
		// Whoever talks to a player stands still, wherever they were going.
		Routines.guide((Mob) (Object) this);
		StoryModule.guide((Mob) (Object) this);
		Listening.holdStill((Mob) (Object) this);
	}
}
