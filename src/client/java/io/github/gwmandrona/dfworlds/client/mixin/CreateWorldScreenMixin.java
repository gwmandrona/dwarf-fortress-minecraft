package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.WorldPicker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.CreateWorldCallback;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A new world starts out as one of the mod's. */
@Mixin(CreateWorldScreen.class)
abstract class CreateWorldScreenMixin {
	@Inject(method = "openFresh(Lnet/minecraft/client/Minecraft;Ljava/lang/Runnable;Lnet/minecraft/client/gui/screens/worldselection/CreateWorldCallback;)V", at = @At("TAIL"))
	private static void dfworlds$suggest(Minecraft minecraft, Runnable onClose, CreateWorldCallback createWorld, CallbackInfo info) {
		WorldPicker.suggest(minecraft.gui.screen());
	}

	@Inject(method = "createFromExisting", at = @At("RETURN"))
	private static void dfworlds$renew(CallbackInfoReturnable<CreateWorldScreen> info) {
		WorldPicker.renew(info.getReturnValue());
	}
}
