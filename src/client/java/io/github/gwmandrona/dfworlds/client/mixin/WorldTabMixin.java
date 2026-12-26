package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.WorldPicker;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** "Customize" says little about picking a world, so the button gets a better name while it does that. */
@Mixin(targets = "net.minecraft.client.gui.screens.worldselection.CreateWorldScreen$WorldTab")
abstract class WorldTabMixin {
	@Shadow
	@Final
	private Button customizeTypeButton;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void dfworlds$nameButton(CreateWorldScreen screen, CallbackInfo info) {
		Component usual = customizeTypeButton.getMessage();
		screen.getUiState().addListener(state ->
			customizeTypeButton.setMessage(WorldPicker.isOurs(state) ? Component.translatable("selectWorld.dfworlds.pick") : usual));
	}
}
