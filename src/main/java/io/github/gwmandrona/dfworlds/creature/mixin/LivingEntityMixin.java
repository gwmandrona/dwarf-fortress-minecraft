package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.guild.Secrets;
import io.github.gwmandrona.dfworlds.alchemy.Powers;
import io.github.gwmandrona.dfworlds.blight.Growths;
import io.github.gwmandrona.dfworlds.creature.Challenge;
import io.github.gwmandrona.dfworlds.creature.Childhood;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.Kin;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.Soldiers;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.creature.TribeLaw;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.hunt.Fittings;
import io.github.gwmandrona.dfworlds.husbandry.Obedience;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
	/** Vanilla pillagers and their kin attack every villager. This keeps the peace the export describes, except in self-defense.
	 *  Those who surrendered neither fight nor are fought, and nobody strikes at a troll that holds someone. */
	@Inject(method = "canAttack", at = @At("RETURN"), cancellable = true)
	private void dfworlds$keepPeace(LivingEntity target, CallbackInfoReturnable<Boolean> result) {
		LivingEntity self = (LivingEntity) (Object) this;
		// Whoever is mad knows no friends.
		if (Powers.isMad(self)) return;
		if (Childhood.isChild(target) || target.entityTags().contains(MobRoles.HELD_TAG) || Surrender.hasSurrendered(self) || Obedience.spares(self, target) || Surrender.hasSurrendered(target)
				// A stray blow turns neither the dead against whoever called them, nor soldiers against whoever fights beside them.
				|| target instanceof ServerPlayer player && Necromancers.isServantOf(self, player) || Soldiers.isComrade(self, target)) {
			result.setReturnValue(false);
			return;
		}
		// Guards and soldiers say so before they fight a player.
		if (result.getReturnValue() && target instanceof ServerPlayer player && self.level() instanceof ServerLevel here && CreatureModule.isDfLevel(here) && Challenge.holdsBack(self, player)) {
			result.setReturnValue(false);
			return;
		}
		if (result.getReturnValue() && self.getLastHurtByMob() != target && MobRoles.of(self) == Role.UNDEAD && (Affliction.isBloodless(target) || Growths.passesForDead(target))) {
			result.setReturnValue(false);
			return;
		}
		if (result.getReturnValue() && self.level() instanceof ServerLevel level && CreatureModule.isDfLevel(level)
				&& self.getLastHurtByMob() != target && (MobRoles.areAtPeace(self, target) || Soldiers.spares(self, target) || TribeLaw.spares(self, target)
					|| Kin.spares(self, target) || Necromancers.spares(self, target))) {
			result.setReturnValue(false);
		}
	}

	/** Every werebeast has a metal it cannot stand. */
	@ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
	private float dfworlds$burnWerebeast(float damage, ServerLevel level, DamageSource source) {
		return Secrets.damageTo((LivingEntity) (Object) this, source, Affliction.damageTo((LivingEntity) (Object) this, source, damage));
	}

	/** Skilled ambushers are noticed from a shorter distance while they sneak. */
	@Inject(method = "getVisibilityPercent", at = @At("RETURN"), cancellable = true)
	private void dfworlds$hideAmbusher(ServerLevel level, Entity watcher, CallbackInfoReturnable<Double> result) {
		result.setReturnValue(result.getReturnValue() * Powers.visibility((LivingEntity) (Object) this));
		if ((Object) this instanceof ServerPlayer player) {
			result.setReturnValue(result.getReturnValue() * PlayerSkills.visibility(player) * Fittings.visibility(player) * Secrets.visibility(player, watcher));
		}
	}
}
