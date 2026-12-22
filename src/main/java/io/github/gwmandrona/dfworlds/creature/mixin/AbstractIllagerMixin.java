package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.illager.AbstractIllager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractIllager.class)
abstract class AbstractIllagerMixin {
	/** Vanilla treats all illagers as friends. Here some are goblins and some are bandits, who fight each other. */
	@Inject(method = "considersEntityAsAlly", at = @At("RETURN"), cancellable = true)
	private void dfworlds$knowRivals(Entity other, CallbackInfoReturnable<Boolean> result) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (result.getReturnValue() && other instanceof LivingEntity rival && self.level() instanceof ServerLevel level
				&& CreatureModule.isDfLevel(level) && MobRoles.areEnemies(self, rival)) {
			result.setReturnValue(false);
		}
	}
}
