package io.github.gwmandrona.dfworlds.season.mixin;

import io.github.gwmandrona.dfworlds.season.Farming;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({CropBlock.class, StemBlock.class, SweetBerryBushBlock.class})
abstract class GrowthMixin {
	/** Only touched by the server's own thread. */
	@Unique
	private static boolean dfworlds$again;

	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void dfworlds$restInWinter(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		if (Farming.rests(level, pos)) info.cancel();
	}

	@Inject(method = "randomTick", at = @At("RETURN"))
	private void dfworlds$hurryInSpring(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		if (dfworlds$again || !Farming.hurries(level, pos, random)) return;
		BlockState now = level.getBlockState(pos);
		if (!now.is(state.getBlock())) return;
		dfworlds$again = true;
		try {
			now.randomTick(level, pos, random);
		} finally {
			dfworlds$again = false;
		}
	}
}
