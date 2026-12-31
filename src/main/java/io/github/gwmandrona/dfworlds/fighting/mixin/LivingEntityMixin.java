package io.github.gwmandrona.dfworlds.fighting.mixin;

import io.github.gwmandrona.dfworlds.fighting.Combatants;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float dfworlds$fight(float damage, ServerLevel level, DamageSource source) {
		return Combatants.damageTo((LivingEntity) (Object) this, source, damage);
	}
}
