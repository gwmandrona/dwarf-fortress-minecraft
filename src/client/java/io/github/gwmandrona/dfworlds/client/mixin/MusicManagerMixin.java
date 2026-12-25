package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.Sounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.MusicManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Minecraft's music and the mod's take turns. */
@Mixin(MusicManager.class)
abstract class MusicManagerMixin {
	@Shadow
	@Final
	private Minecraft minecraft;
	@Shadow
	private SoundInstance currentMusic;

	@Inject(method = "tick()V", at = @At("HEAD"), cancellable = true)
	private void dfworlds$takeTurns(CallbackInfo info) {
		boolean playing = currentMusic != null && minecraft.getSoundManager().isActive(currentMusic);
		if (Sounds.wantsSilence(playing) && !playing) {
			info.cancel();
		}
	}
}
