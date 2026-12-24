package io.github.gwmandrona.dfworlds.smithing.mixin;

import io.github.gwmandrona.dfworlds.smithing.Forge;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ResultSlot.class)
abstract class ResultSlotMixin {
	/** After a quick move, nothing is left of the item here, so it is not judged twice. */
	@Inject(method = "onTake", at = @At("HEAD"))
	private void dfworlds$judgeWork(Player player, ItemStack made, CallbackInfo info) {
		Forge.made(made, player);
	}
}
