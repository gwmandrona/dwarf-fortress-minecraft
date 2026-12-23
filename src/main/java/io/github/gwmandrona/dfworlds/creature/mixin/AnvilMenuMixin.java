package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import net.minecraft.network.protocol.game.ClientboundContainerSetDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.ItemCombinerMenu;
import net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin extends ItemCombinerMenu {
	@Shadow
	@Final
	private DataSlot cost;
	@Shadow
	private boolean onlyRenaming;

	private AnvilMenuMixin(MenuType<?> type, int id, Inventory inventory, ContainerLevelAccess access, ItemCombinerMenuSlotDefinition slots) {
		super(type, id, inventory, access, slots);
	}

	/** Work that vanilla calls too expensive stays so: its result is empty by now. */
	@Inject(method = "createResult", at = @At("RETURN"))
	private void dfworlds$workCheaper(CallbackInfo info) {
		if (!(player instanceof ServerPlayer smith) || resultSlots.isEmpty()) {
			return;
		}
		int cheaper = EverydaySkills.anvilCost(smith, cost.get());
		if (cheaper < cost.get()) {
			cost.set(cheaper);
			// The client works out vanilla's cost by itself, so tell it even when the last cost sent was the same.
			smith.connection.send(new ClientboundContainerSetDataPacket(containerId, 0, cheaper));
		}
	}

	@Inject(method = "onTake", at = @At("HEAD"))
	private void dfworlds$learnSmithing(Player taker, ItemStack taken, CallbackInfo info) {
		if (!onlyRenaming) {
			EverydaySkills.usedAnvil(taker, cost.get());
		}
	}
}
