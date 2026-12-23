package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ResultSlot.class)
abstract class ResultSlotMixin {
	@Shadow
	@Final
	private CraftingContainer craftSlots;
	@Shadow
	@Final
	private Player player;
	@Shadow
	private int removeCount;

	/** The ingredients are still on the grid here. */
	@Inject(method = "checkTakeAchievements", at = @At("HEAD"))
	private void dfworlds$learnCrafting(ItemStack made, CallbackInfo info) {
		if (removeCount > 0) {
			EverydaySkills.crafted(player, made, craftSlots.getItems(), removeCount);
		}
	}
}
