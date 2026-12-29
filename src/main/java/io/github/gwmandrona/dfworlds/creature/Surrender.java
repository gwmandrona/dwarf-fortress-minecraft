package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/** A beaten enemy who is alone gives up to the player. Using it with an empty hand lets it go. */
public final class Surrender {
	private enum State { SURRENDERED, RELEASED }

	private static final AttachmentType<State> STATE =
		AttachmentRegistry.createPersistent(CreatureData.id("surrender"), Codec.STRING.xmap(State::valueOf, State::name));

	private Surrender() {
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (victim instanceof Mob mob && mob.isAlive() && source.getEntity() instanceof ServerPlayer player
					&& mob.level() instanceof ServerLevel level && CreatureModule.isDfLevel(level)
					&& !hasSurrendered(mob) && MobBehavior.wantsToSurrender(mob)) {
				giveUp(mob, player, level);
			}
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer victor && entity instanceof Mob mob
					&& victor.getMainHandItem().isEmpty() && mob.getAttached(STATE) == State.SURRENDERED) {
				release(mob, victor);
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});
	}

	/** True from the moment it gives up, and still after it is let go. It never fights again. */
	public static boolean hasSurrendered(LivingEntity entity) {
		return entity.hasAttached(STATE);
	}

	/** True while it waits for the player to decide. */
	static boolean isWaiting(LivingEntity entity) {
		return entity.getAttached(STATE) == State.SURRENDERED;
	}

	/** Marks an outlaw who should not just be let go. Their hands are tied by the job of bounty hunter. */
	public static final String OUTLAW_TAG = "dfworlds.outlaw";

	private static void giveUp(Mob mob, ServerPlayer victor, ServerLevel level) {
		mob.setAttached(STATE, State.SURRENDERED);
		mob.setTarget(null);
		mob.setAggressive(false);
		mob.getNavigation().stop();
		ItemStack weapon = mob.getMainHandItem();
		if (!weapon.isEmpty()) {
			mob.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			mob.spawnAtLocation(level, weapon);
		}
		victor.sendSystemMessage(Component.literal(
			mob.getName().getString() + " surrenders. " + (mob.entityTags().contains(OUTLAW_TAG) ? "Use them with an empty hand to tie their hands." : "Use it with an empty hand to let it go.")));
	}

	private static void release(Mob mob, ServerPlayer victor) {
		mob.setAttached(STATE, State.RELEASED);
		Standing.earn(victor, MobRoles.civilizationOf(mob), Reputation.Deed.SPARED.change());
		victor.sendOverlayMessage(Component.literal("You let it go."));
	}
}
