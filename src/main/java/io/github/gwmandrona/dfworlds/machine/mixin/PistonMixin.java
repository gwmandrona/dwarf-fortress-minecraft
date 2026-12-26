package io.github.gwmandrona.dfworlds.machine.mixin;

import io.github.gwmandrona.dfworlds.machine.Links;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Pistons look for signals in their own way. */
@Mixin(PistonBaseBlock.class)
abstract class PistonMixin {
	@Inject(method = "getNeighborSignal", at = @At("RETURN"), cancellable = true)
	private void dfworlds$linked(SignalGetter level, BlockPos pos, Direction facing, CallbackInfoReturnable<Boolean> info) {
		if (!info.getReturnValue() && level instanceof ServerLevel land && Links.isOn(land, pos)) info.setReturnValue(true);
	}
}
