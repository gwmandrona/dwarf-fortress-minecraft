package io.github.gwmandrona.dfworlds.hunt.mixin;

import io.github.gwmandrona.dfworlds.hunt.Carcasses;
import io.github.gwmandrona.dfworlds.hunt.Wounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	private static final int LIES = 19;

	/** The right weapon at the right moment hurts more. */
	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float dfworlds$woundBeast(float damage, ServerLevel level, DamageSource source) { return Wounds.damageTo((LivingEntity) (Object) this, level, source, damage); }

	@Inject(method = "heal", at = @At("HEAD"), cancellable = true)
	private void dfworlds$staysHurt(float health, CallbackInfo info) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!self.level().isClientSide() && Wounds.isReeling(self)) info.cancel();
	}

	/** Leaves the body of a beast where it is for as long as there is something to cut out of it. */
	@Inject(method = "tickDeath", at = @At("HEAD"), cancellable = true)
	private void dfworlds$leaveBody(CallbackInfo info) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (self.level().isClientSide() || self.deathTime < LIES || !Carcasses.stays(self)) return;
		self.deathTime = LIES;
		info.cancel();
	}
}
