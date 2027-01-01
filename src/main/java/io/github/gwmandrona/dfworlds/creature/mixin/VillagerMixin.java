package io.github.gwmandrona.dfworlds.creature.mixin;

import io.github.gwmandrona.dfworlds.society.Routines;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import org.spongepowered.asm.mixin.Unique;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import io.github.gwmandrona.dfworlds.coin.Market;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Guards;
import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.fighting.Duels;
import io.github.gwmandrona.dfworlds.story.Scarcity;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Villager.class)
abstract class VillagerMixin {
	/** Vanilla villagers cannot hit anything. The value matters only for companions and guards. */
	@Inject(method = "createAttributes", at = @At("RETURN"))
	private static void dfworlds$canFight(CallbackInfoReturnable<AttributeSupplier.Builder> result) {
		result.getReturnValue().add(Attributes.ATTACK_DAMAGE, 1);
	}

	/** A companion follows its leader instead of a villager's daily routine, and a guard has no time for it in a fight. */
	@WrapWithCondition(method = "customServerAiStep", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/entity/ai/Brain;tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/LivingEntity;)V"))
	private boolean dfworlds$leaveRoutine(Brain<Villager> brain, ServerLevel level, LivingEntity villager) {
		Villager self = (Villager) (Object) this;
		return !Companions.isTravelling(self) && !Guards.isFighting(self) && !Duels.isDueling(self);
	}

	@Unique
	private WalkTarget dfworlds$way;

	@Inject(method = "customServerAiStep", at = @At("HEAD"))
	private void dfworlds$rememberWay(ServerLevel level, CallbackInfo info) {
		dfworlds$way = ((Villager) (Object) this).getBrain().getMemory(MemoryModuleType.WALK_TARGET).orElse(null);
	}

	/** People in a town do not stroll about for nothing. */
	@Inject(method = "customServerAiStep", at = @At("TAIL"))
	private void dfworlds$settle(ServerLevel level, CallbackInfo info) {
		Routines.settle((Villager) (Object) this, dfworlds$way);
	}

	/** The anvils and looms in a town belong to those who live there. History knows who has which trade, so nobody else takes one up because of them. */
	@Inject(method = "customServerAiStep", at = @At("HEAD"))
	private void dfworlds$keepTrade(ServerLevel level, CallbackInfo info) {
		Villager self = (Villager) (Object) this;
		if (!self.getVillagerData().profession().is(VillagerProfession.NONE) || NamedCreatures.figureId(self) < 0) return;
		self.getBrain().getMemory(MemoryModuleType.POTENTIAL_JOB_SITE).filter(site -> site.dimension() == level.dimension()
			&& StoryModule.storyOf(level).filter(story -> story.isBuilt(site.pos())).isPresent()).ifPresent(site -> {
			self.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
			self.getBrain().eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
		});
	}

	/** Minecraft's own trades are for emeralds. */
	@Inject(method = "startTrading", at = @At("HEAD"))
	private void dfworlds$useCoins(Player player, CallbackInfo info) {
		Market.prepare((Villager) (Object) this, ((Villager) (Object) this).getOffers());
	}

	/** Right after vanilla's own discounts, before the prices are shown. */
	@Inject(method = "updateSpecialPrices", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/entity/npc/villager/Villager;getTradingPlayer()Lnet/minecraft/world/entity/player/Player;"))
	private void dfworlds$haggle(Player player, CallbackInfo info) {
		EverydaySkills.discount(player, ((Villager) (Object) this).getOffers());
		Market.glut(player, ((Villager) (Object) this).getOffers());
		Scarcity.price((Villager) (Object) this, ((Villager) (Object) this).getOffers());
	}
}
