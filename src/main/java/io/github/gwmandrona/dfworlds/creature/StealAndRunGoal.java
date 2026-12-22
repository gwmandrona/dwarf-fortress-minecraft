package io.github.gwmandrona.dfworlds.creature;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Creeps up on a player from behind, takes something from the backpack, and runs. Backs off when it is seen or hurt. */
final class StealAndRunGoal extends Goal {
	private static final double NOTICE_RANGE = 24;
	private static final double SPOTTED_RANGE = 8;
	private static final double REACH = 1.8;
	private static final int SCARED_TICKS = 100;
	private static final int MOST_ITEMS = 8;
	/** The hotbar is slots 0 to 8. Taking what the player holds ready would be too harsh. */
	private static final int FIRST_BACKPACK_SLOT = 9;
	private static final int BACKPACK_END = 36;

	private final PathfinderMob thief;
	private Player victim;
	private long scaredUntil;

	StealAndRunGoal(PathfinderMob thief) {
		this.thief = thief;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		victim = thief.level().getNearestPlayer(thief, NOTICE_RANGE);
		return victim != null && !victim.isCreative() && victim.isAlive();
	}

	@Override
	public boolean canContinueToUse() {
		return victim.isAlive() && !victim.isCreative() && !victim.isSpectator() && thief.distanceTo(victim) < NOTICE_RANGE * 2;
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void stop() {
		victim = null;
		thief.getNavigation().stop();
	}

	@Override
	public void tick() {
		long now = thief.level().getGameTime();
		if (thief.hurtTime > 0 || thief.distanceTo(victim) < SPOTTED_RANGE && isWatched()) {
			if (now >= scaredUntil) {
				thief.getNavigation().stop();
			}
			scaredUntil = now + SCARED_TICKS;
		}
		if (now < scaredUntil || !thief.getMainHandItem().isEmpty()) {
			run();
		} else if (thief.distanceTo(victim) < REACH) {
			steal();
			scaredUntil = now + SCARED_TICKS;
		} else if (thief.getNavigation().isDone() || thief.tickCount % 10 == 0) {
			thief.getNavigation().moveTo(victim, 1.0);
		}
	}

	private boolean isWatched() {
		Vec3 toThief = thief.getEyePosition().subtract(victim.getEyePosition()).normalize();
		return victim.getViewVector(1).dot(toThief) > 0.5 && victim.hasLineOfSight(thief);
	}

	private void run() {
		if (thief.getNavigation().isDone()) {
			Vec3 away = DefaultRandomPos.getPosAway(thief, 16, 7, victim.position());
			if (away != null) {
				thief.getNavigation().moveTo(away.x, away.y, away.z, 1.3);
			}
		}
	}

	private void steal() {
		thief.getNavigation().stop();
		List<Integer> full = new ArrayList<>();
		for (int slot = FIRST_BACKPACK_SLOT; slot < BACKPACK_END; slot++) {
			if (!victim.getInventory().getItem(slot).isEmpty()) {
				full.add(slot);
			}
		}
		if (full.isEmpty()) {
			return;
		}
		ItemStack loot = victim.getInventory().removeItem(full.get(thief.getRandom().nextInt(full.size())), MOST_ITEMS);
		thief.setItemSlot(EquipmentSlot.MAINHAND, loot);
		// Killing the thief always gives the loot back, and it does not vanish with it.
		thief.setGuaranteedDrop(EquipmentSlot.MAINHAND);
		thief.setPersistenceRequired();
		victim.sendOverlayMessage(Component.literal("A kobold stole your ").append(loot.getHoverName()).append("!"));
	}
}
