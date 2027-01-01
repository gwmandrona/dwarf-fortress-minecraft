package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.society.Alarm;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.schedule.Activity;

/** People stand still and face whoever they talk with, unless they are in danger. Afterwards they go on with their day. */
public final class Listening {
	/** How far away a player can still talk to someone. */
	public static final double TALKING_DISTANCE = 8;
	/** On someone who has no thought for anything but their work, and stays where they are. */
	public static final String ABSORBED_TAG = "dfworlds.mood";
	/** The same for people at a fire that nobody should know of. */
	public static final String RITE_TAG = "dfworlds.rite";
	/** How long someone waits for more after speaking in the chat, where nothing tells when the player is done. */
	private static final int CHAT_TICKS = 200;
	private static final int ALARM_TICKS = 100;

	private record Talk(ServerPlayer player, Mob speaker, long until) {
		boolean isOver() {
			return player.isRemoved() || !player.isAlive() || speaker.isRemoved() || !speaker.isAlive() || player.level() != speaker.level()
				|| player.distanceTo(speaker) > TALKING_DISTANCE || speaker.level().getGameTime() > until;
		}
	}

	/** By player, because each can only talk to one person at a time. */
	private static final Map<UUID, Talk> TALKS = new HashMap<>();

	private Listening() {
	}

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> TALKS.values().removeIf(Talk::isOver));
		// A single player's next world runs in the same program.
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> TALKS.clear());
	}

	/**
	 * Called each time someone says something to a player.
	 *
	 * @param saysWhenDone true if {@link #end} will be called once the player is done
	 */
	public static void begin(ServerPlayer player, LivingEntity speaker, boolean saysWhenDone) {
		if (speaker instanceof Mob mob) {
			TALKS.put(player.getUUID(), new Talk(player, mob, saysWhenDone ? Long.MAX_VALUE : mob.level().getGameTime() + CHAT_TICKS));
		}
	}

	public static void end(ServerPlayer player) {
		TALKS.remove(player.getUUID());
	}

	/** True while someone stands still for this player. */
	public static boolean hasListener(ServerPlayer player) {
		return TALKS.containsKey(player.getUUID());
	}

	/** True while someone stands still for a player. */
	public static boolean isListening(Mob speaker) {
		return TALKS.values().stream().anyMatch(talk -> talk.speaker() == speaker && !talk.isOver());
	}

	/** Called every tick after a mob has decided where to go, and before it moves. */
	public static void holdStill(Mob mob) {
		boolean absorbed = mob.entityTags().contains(ABSORBED_TAG) || mob.entityTags().contains(RITE_TAG);
		if (TALKS.isEmpty() && !absorbed) {
			return;
		}
		ServerPlayer player = TALKS.values().stream().filter(talk -> talk.speaker() == mob && !talk.isOver()).map(Talk::player).findFirst().orElse(null);
		if (player == null && !absorbed || isInDanger(mob)) {
			return;
		}
		mob.getNavigation().stop();
		if (mob.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET)) {
			mob.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		}
		// Stopping the path does not cancel the step already being taken.
		mob.getMoveControl().setWantedPosition(mob.getX(), mob.getY(), mob.getZ(), 0);
		if (player != null && !mob.isSleeping()) {
			mob.getLookControl().setLookAt(player, 30, 30);
		}
	}

	/** True while someone has more urgent things to do than talk. */
	public static boolean isInDanger(Mob mob) {
		return mob.getTarget() != null || mob.getBrain().isActive(Activity.PANIC) || Alarm.isAlarmed(mob) || mob.isOnFire()
			|| mob.getLastHurtByMob() != null && mob.tickCount - mob.getLastHurtByMobTimestamp() < ALARM_TICKS;
	}
}
