package io.github.gwmandrona.dfworlds.coin.mixin;

import io.github.gwmandrona.dfworlds.coin.Money;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coins need no room among a player's things, so they can be picked up even with full hands. */
@Mixin(ItemEntity.class)
abstract class ItemEntityMixin {
	@Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
	private void dfworlds$intoThePurse(Player player, CallbackInfo info) {
		if (player instanceof ServerPlayer finder && Money.pickUp(finder, (ItemEntity) (Object) this)) {
			info.cancel();
		}
	}
}
