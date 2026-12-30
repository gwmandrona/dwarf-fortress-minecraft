package io.github.gwmandrona.dfworlds.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.gwmandrona.dfworlds.ship.Ship;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Sneaking does not take anyone off a ship, so nobody says that it does. */
@Mixin(ClientPacketListener.class)
abstract class MountMessageMixin {
	@WrapOperation(method = "handleSetEntityPassengersPacket", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Hud;setOverlayMessage(Lnet/minecraft/network/chat/Component;Z)V"))
	private void dfworlds$aboard(Hud hud, Component message, boolean animated, Operation<Void> show) {
		if (Minecraft.getInstance().player == null || !(Minecraft.getInstance().player.getVehicle() instanceof Ship)) show.call(hud, message, animated);
	}
}
