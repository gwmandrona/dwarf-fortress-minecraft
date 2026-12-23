package io.github.gwmandrona.dfworlds.terrain.mixin;

import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps trees, mushrooms and boulders out of buildings. Everything that grows while land is made goes through here. */
@Mixin(WorldGenRegion.class)
abstract class WorldGenRegionMixin {
	@Shadow @Final private ServerLevel level;

	@Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"), cancellable = true)
	private void dfworlds$leaveBuildingsAlone(BlockPos pos, BlockState state, int flags, int limit, CallbackInfoReturnable<Boolean> result) {
		if (level.getChunkSource().getGenerator() instanceof DfChunkGenerator generator && generator.keepsOut(pos, state)) {
			result.setReturnValue(false);
		}
	}
}
