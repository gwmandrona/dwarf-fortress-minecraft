package io.github.gwmandrona.dfworlds.smithing.mixin;

import io.github.gwmandrona.dfworlds.smithing.Forge;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractCraftingMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({CraftingMenu.class, InventoryMenu.class})
abstract class CraftingMenusMixin {
	/** With a quick move, the item is in the inventory before the slot hears of it. If there is no room, nothing is made. */
	@Inject(method = "quickMoveStack", at = @At("HEAD"))
	private void dfworlds$judgeWork(Player player, int index, CallbackInfoReturnable<ItemStack> info) {
		AbstractCraftingMenu menu = (AbstractCraftingMenu) (Object) this;
		if (index == menu.getResultSlot().index && player.getInventory().getFreeSlot() >= 0) {
			Forge.made(menu.getResultSlot().getItem(), player);
		}
	}
}
