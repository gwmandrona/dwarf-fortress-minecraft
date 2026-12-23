package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractVillager.class)
abstract class AbstractVillagerMixin {
	@Shadow
	public abstract Player getTradingPlayer();

	@Inject(method = "notifyTrade", at = @At("HEAD"))
	private void dfworlds$learnTrading(MerchantOffer offer, CallbackInfo info) {
		EverydaySkills.traded(getTradingPlayer(), offer);
	}
}
