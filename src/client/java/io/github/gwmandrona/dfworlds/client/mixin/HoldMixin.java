package io.github.gwmandrona.dfworlds.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import io.github.gwmandrona.dfworlds.client.ShipClient;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Nothing drifts about in the dry hold of a ship. */
@Mixin(ClientLevel.class)
abstract class HoldMixin {
	@WrapOperation(method = "doAnimateTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/material/FluidState;animateTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"))
	private void dfworlds$dry(FluidState water, Level level, BlockPos pos, RandomSource random, Operation<Void> animate) {
		if (!ShipClient.isDry(Vec3.atCenterOf(pos))) animate.call(water, level, pos, random);
	}
}
