package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
abstract class BlockItemMixin {
	/** Remembers placed blocks, so breaking them again is no practice. */
	@Inject(method = "placeBlock", at = @At("RETURN"))
	private void dfworlds$rememberPlaced(BlockPlaceContext context, BlockState state, CallbackInfoReturnable<Boolean> result) {
		if (result.getReturnValue() && context.getLevel() instanceof ServerLevel level) {
			EverydaySkills.placed(level, context.getClickedPos(), state);
		}
	}
}
