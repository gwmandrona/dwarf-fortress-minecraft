package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.civic.Drinking;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FoodProperties.class)
abstract class DrinkMixin {
	/** The drinks of taverns are more than honey. */
	@Inject(method = "onConsume", at = @At("TAIL"))
	private void dfworlds$drink(Level level, LivingEntity who, ItemStack what, Consumable consumable, CallbackInfo info) {
		Drinking.consumed(who, what);
		Affliction.consumed(who, what);
	}
}
