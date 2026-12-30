package io.github.gwmandrona.dfworlds.client.mixin;

import io.github.gwmandrona.dfworlds.client.CursedSky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class CursedRainMixin {
	/** Cursed rain falls from a clear sky, too. The server knows nothing of this. */
	@Inject(method = "getRainLevel", at = @At("RETURN"), cancellable = true)
	private void dfworlds$rainAnyway(float partialTick, CallbackInfoReturnable<Float> info) {
		if ((Object) this instanceof ClientLevel && CursedSky.rain() > info.getReturnValue()) info.setReturnValue(CursedSky.rain());
	}
}
