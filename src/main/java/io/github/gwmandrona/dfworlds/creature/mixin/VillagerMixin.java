package io.github.gwmandrona.dfworlds.creature.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import io.github.gwmandrona.dfworlds.creature.Companions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Villager.class)
abstract class VillagerMixin {
	/** Vanilla villagers cannot hit anything. The value matters only for companions. */
	@Inject(method = "createAttributes", at = @At("RETURN"))
	private static void dfworlds$canFight(CallbackInfoReturnable<AttributeSupplier.Builder> result) {
		result.getReturnValue().add(Attributes.ATTACK_DAMAGE, 1);
	}

	/** A companion follows its leader instead of a villager's daily routine. */
	@WrapWithCondition(method = "customServerAiStep", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/entity/ai/Brain;tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V"))
	private boolean dfworlds$leaveRoutine(Brain<Villager> brain, ServerLevel level, LivingEntity villager) {
		return !Companions.isTravelling((Villager) (Object) this);
	}
}
