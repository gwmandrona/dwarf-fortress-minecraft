package io.github.gwmandrona.dfworlds.ui;

import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.Threats;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;

/**
 * Whom the mini-map and the compass show. People nearby always show. An enemy shows only once the player has seen it or
 * was hurt by it, so that ambushes stay ambushes.
 */
public final class Lookout {
	private static final int CHECK_TICKS = 10;
	private static final double RANGE = 48;
	/** People on another floor or in a cave below are not nearby. */
	private static final double FLOORS = 16;
	/** How far away something in the dark can be made out. */
	private static final double RANGE_IN_DARK = 16;
	private static final int DARK = 4;
	/** The cosine of the widest angle from where the player looks. */
	private static final double IN_VIEW = 0.5;
	/** How long the player keeps track of an enemy that went out of sight. */
	private static final int REMEMBERED_TICKS = 200;
	private static final int MOST = 64;

	/** A player who respawns is a new object, and starts afresh. */
	private static final Map<ServerPlayer, Watch> WATCHES = new WeakHashMap<>();

	private static final class Watch {
		/** When each enemy was last seen, by entity id. */
		private final Map<Integer, Long> enemies = new HashMap<>();
		private List<Sighting> sent = List.of();
	}

	private Lookout() {
	}

	static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if ((server.getTickCount() + player.getId()) % CHECK_TICKS == 0 && ServerPlayNetworking.canSend(player, Payloads.Nearby.TYPE)) {
					Watch watch = WATCHES.computeIfAbsent(player, p -> new Watch());
					List<Sighting> now = CreatureModule.isDfLevel(player.level()) ? look(player, watch) : List.of();
					if (!now.equals(watch.sent)) {
						watch.sent = now;
						ServerPlayNetworking.send(player, new Payloads.Nearby(now));
					}
				}
			}
		});
	}

	/** Everyone the player is aware of now, nearest first. */
	public static List<Sighting> look(ServerPlayer player) {
		return look(player, WATCHES.computeIfAbsent(player, p -> new Watch()));
	}

	private static List<Sighting> look(ServerPlayer player, Watch watch) {
		long now = player.level().getGameTime();
		watch.enemies.values().removeIf(seen -> now - seen > REMEMBERED_TICKS);
		List<LivingEntity> around = player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(RANGE),
			other -> other != player && other.isAlive() && other.distanceTo(player) <= RANGE);
		around.sort(Comparator.comparingDouble(player::distanceToSqr));
		List<Sighting> sightings = new ArrayList<>();
		for (LivingEntity other : around) {
			Sighting.Kind kind = kindOf(other, player, watch, now);
			if (kind != null) {
				sightings.add(new Sighting(other.getId(), kind));
				if (sightings.size() == MOST) {
					break;
				}
			}
		}
		return sightings;
	}

	/** Null if the player should not be told about it. */
	private static Sighting.Kind kindOf(LivingEntity other, ServerPlayer player, Watch watch, long now) {
		if (other instanceof Mob mob && Threats.threatens(mob, player)) {
			if (player.getLastHurtByMob() == mob || sees(player, mob)) {
				watch.enemies.put(mob.getId(), now);
			}
			return watch.enemies.containsKey(mob.getId()) ? Sighting.Kind.ENEMY : null;
		}
		if (other.isInvisible() || Math.abs(other.getY() - player.getY()) > FLOORS) {
			return null;
		}
		if (other instanceof Villager villager && Companions.isCompanionOf(villager, player)) {
			return Sighting.Kind.COMPANION;
		}
		return isPerson(other) ? Sighting.Kind.PERSON : null;
	}

	private static boolean isPerson(LivingEntity other) {
		if (other instanceof Player person) {
			return !person.isSpectator() && !person.isCrouching();
		}
		Role role = MobRoles.of(other);
		return other instanceof AbstractVillager || role == Role.CITIZEN || role == Role.SOLDIER || role == Role.GOBLIN || role == Role.BANDIT
			|| role == Role.TRIBESMAN;
	}

	private static boolean sees(ServerPlayer player, Mob mob) {
		if (mob.isInvisible() || player.isSpectator()) {
			return false;
		}
		boolean dark = player.level().getMaxLocalRawBrightness(mob.blockPosition()) <= DARK && !player.hasEffect(MobEffects.NIGHT_VISION);
		return player.distanceTo(mob) <= (dark ? RANGE_IN_DARK : RANGE)
			&& player.getLookAngle().dot(mob.getEyePosition().subtract(player.getEyePosition()).normalize()) >= IN_VIEW
			&& player.hasLineOfSight(mob);
	}
}
