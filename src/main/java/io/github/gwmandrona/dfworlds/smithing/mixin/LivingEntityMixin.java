package io.github.gwmandrona.dfworlds.smithing.mixin;

import io.github.gwmandrona.dfworlds.smithing.Blows;
import io.github.gwmandrona.dfworlds.smithing.Trait;
import io.github.gwmandrona.dfworlds.smithing.Traits;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float dfworlds$strike(float damage, ServerLevel level, DamageSource source) {
		return Blows.damageTo((LivingEntity) (Object) this, source, damage);
	}

	/** The chain of a flail swings around whatever is held against it. */
	@Inject(method = "applyItemBlocking", at = @At("HEAD"), cancellable = true)
	private void dfworlds$swingAround(ServerLevel level, DamageSource source, float damage, CallbackInfoReturnable<Optional<Float>> result) {
		if (Blows.isBlow(source) && Blows.goesAroundShields(source.getWeaponItem())) {
			result.setReturnValue(Optional.empty());
		}
	}

	@Inject(method = "getVisibilityPercent", at = @At("RETURN"), cancellable = true)
	private void dfworlds$hideQuiet(ServerLevel level, Entity watcher, CallbackInfoReturnable<Double> result) {
		result.setReturnValue(result.getReturnValue() * (1 - Traits.worn((LivingEntity) (Object) this, Trait.QUIET) / 100));
	}
}
