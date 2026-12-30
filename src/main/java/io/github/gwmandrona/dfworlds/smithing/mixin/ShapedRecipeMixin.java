package io.github.gwmandrona.dfworlds.smithing.mixin;

import io.github.gwmandrona.dfworlds.smithing.Cast;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.ShapedRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ShapedRecipe.class)
abstract class ShapedRecipeMixin {
	@Inject(method = "assemble(Lnet/minecraft/world/item/crafting/CraftingInput;)Lnet/minecraft/world/item/ItemStack;", at = @At("RETURN"))
	private void dfworlds$passAlloy(CraftingInput input, CallbackInfoReturnable<ItemStack> info) {
		Cast.pass(input.items(), info.getReturnValue());
	}
}
