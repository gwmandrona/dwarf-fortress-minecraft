package io.github.gwmandrona.dfworlds.client.mixin;

import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets the guide open on the item that the mouse points at. */
@Mixin(AbstractContainerScreen.class)
public interface ContainerScreenAccess {
	@Invoker("getHoveredSlot")
	SlotWidget dfworlds$hovered();
}
