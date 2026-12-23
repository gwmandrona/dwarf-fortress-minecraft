package io.github.gwmandrona.dfworlds.creature.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FishingHook.class)
abstract class FishingHookMixin {
	@Shadow
	public abstract Player getPlayerOwner();

	@Shadow
	public abstract boolean isOpenWaterFishing();

	/** The third random number is the wait for a fish to show up. The others time the bite itself. */
	@ModifyExpressionValue(method = "catchingFish", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/util/Mth;nextInt(Lnet/minecraft/util/RandomSource;II)I", ordinal = 2))
	private int dfworlds$lureSooner(int ticks) {
		Player owner = getPlayerOwner();
		return owner == null ? ticks : EverydaySkills.fishingWait(owner, ticks);
	}

	/** The second trigger is for a catch, the first for pulling a creature in. */
	@Inject(method = "retrieve", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/advancements/triggers/FishingRodHookedTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/projectile/FishingHook;Ljava/util/Collection;)V",
		ordinal = 1))
	private void dfworlds$learnFishing(ItemStack rod, CallbackInfoReturnable<Integer> result) {
		if (getPlayerOwner() instanceof ServerPlayer owner) {
			EverydaySkills.caught(owner, isOpenWaterFishing());
		}
	}
}
