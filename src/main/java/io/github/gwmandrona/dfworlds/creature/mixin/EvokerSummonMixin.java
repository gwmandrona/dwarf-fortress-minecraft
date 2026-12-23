package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Necromancy;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.monster.illager.Evoker;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "net.minecraft.world.entity.monster.illager.Evoker$EvokerSummonSpellGoal")
abstract class EvokerSummonMixin {
	@Shadow
	@Final
	Evoker this$0;

	@Inject(method = "canUse", at = @At("RETURN"), cancellable = true)
	private void dfworlds$limitServants(CallbackInfoReturnable<Boolean> result) {
		if (result.getReturnValue() && dfworlds$isNecromancer() && !Necromancy.canCallMore(this$0)) {
			result.setReturnValue(false);
		}
	}

	@Inject(method = "performSpellCasting", at = @At("HEAD"), cancellable = true)
	private void dfworlds$callSkeletons(CallbackInfo info) {
		if (dfworlds$isNecromancer()) {
			Necromancy.callSkeletons(this$0);
			info.cancel();
		}
	}

	private boolean dfworlds$isNecromancer() {
		return this$0.level() instanceof ServerLevel level && CreatureModule.isDfLevel(level);
	}
}
