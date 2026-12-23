package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Kin;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Soldiers;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	/** Vanilla pillagers and their kin attack every villager. This keeps the peace the export describes, except in self-defense.
	 *  Those who surrendered neither fight nor are fought. */
	@Inject(method = "canAttack", at = @At("RETURN"), cancellable = true)
	private void dfworlds$keepPeace(LivingEntity target, CallbackInfoReturnable<Boolean> result) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (Surrender.hasSurrendered(self) || Surrender.hasSurrendered(target)
				// A stray blow does not turn the dead against whoever called them.
				|| target instanceof ServerPlayer player && Necromancers.isServantOf(self, player)) {
			result.setReturnValue(false);
			return;
		}
		if (result.getReturnValue() && self.level() instanceof ServerLevel level && CreatureModule.isDfLevel(level)
				&& self.getLastHurtByMob() != target && (MobRoles.areAtPeace(self, target) || Soldiers.spares(self, target)
					|| Kin.spares(self, target) || Necromancers.spares(self, target))) {
			result.setReturnValue(false);
		}
	}


	/** Skilled ambushers are noticed from a shorter distance while they sneak. */
	@Inject(method = "getVisibilityPercent", at = @At("RETURN"), cancellable = true)
	private void dfworlds$hideAmbusher(ServerLevel level, Entity watcher, CallbackInfoReturnable<Double> result) {
		if ((Object) this instanceof ServerPlayer player) {
			result.setReturnValue(result.getReturnValue() * PlayerSkills.visibility(player));
		}
	}
}
