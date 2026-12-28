package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.story.Legends;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	/** Before anything they carry falls to the ground, because it may have to go into their grave. */
	@Inject(method = "die", at = @At("HEAD"))
	private void dfworlds$endLegend(DamageSource cause, CallbackInfo info) {
		Legends.dying((ServerPlayer) (Object) this, cause);
		Money.drop((ServerPlayer) (Object) this);
	}
}
