package io.github.gwmandrona.dfworlds.smithing.mixin;

import io.github.gwmandrona.dfworlds.smithing.Workmanship;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.item.crafting.SmithingTransformRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SmithingTransformRecipe.class)
abstract class SmithingTransformRecipeMixin {
	/** Otherwise something made well would keep the durability of diamond. */
	@Inject(method = "assemble(Lnet/minecraft/world/item/crafting/SmithingRecipeInput;)Lnet/minecraft/world/item/ItemStack;", at = @At("RETURN"))
	private void dfworlds$keepQuality(SmithingRecipeInput input, CallbackInfoReturnable<ItemStack> info) {
		Workmanship.upgraded(info.getReturnValue());
	}
}
