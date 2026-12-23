package io.github.gwmandrona.dfworlds.creature.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FoodProperties.class)
abstract class FoodPropertiesMixin {
	/** A good cook gets more out of a cooked meal. A vampire gets nothing. */
	@WrapOperation(method = "onConsume", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/food/FoodData;eat(Lnet/minecraft/world/food/FoodProperties;)V"))
	private void dfworlds$eatWell(FoodData hunger, FoodProperties value, Operation<Void> eat, @Local(argsOnly = true) LivingEntity eater,
			@Local(argsOnly = true) ItemStack food) {
		if (Affliction.isVampire(eater)) {
			return;
		}
		eat.call(hunger, eater instanceof Player player ? EverydaySkills.meal(player, food, value) : value);
	}
}
