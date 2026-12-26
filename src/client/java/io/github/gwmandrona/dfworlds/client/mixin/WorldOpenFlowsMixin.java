package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.WorldPicker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.worldselection.WorldOpenFlows;
import net.minecraft.server.WorldStem;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stops before a saved game whose Dwarf Fortress export is gone, while there is still a way back. */
@Mixin(WorldOpenFlows.class)
abstract class WorldOpenFlowsMixin {
	@Shadow
	@Final
	private Minecraft minecraft;

	@Inject(method = "openWorldCheckWorldStemCompatibility", at = @At("HEAD"), cancellable = true)
	private void dfworlds$checkExport(LevelStorageSource.LevelStorageAccess access, WorldStem stem, PackRepository packs, Runnable onCancel, CallbackInfo info) {
		WorldPicker.whyNot(stem, () -> {
			stem.close();
			access.safeClose();
			onCancel.run();
		}).ifPresent(screen -> {
			minecraft.gui.setScreen(screen);
			info.cancel();
		});
	}
}
