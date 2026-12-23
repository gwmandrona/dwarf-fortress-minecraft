package io.github.gwmandrona.dfworlds.creature;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Whom soldiers fight. Their bodies belong to mobs that attack every player and villager, so this holds them back. */
public final class Soldiers {
	/** Soldiers forget a player who hit one of them two minutes after the last blow. */
	private static final int GRUDGE_TICKS = 2400;

	/** For each player, the civilizations whose soldiers they hit lately, and when. */
	private static final Map<ServerPlayer, Map<Integer, Long>> GRUDGES = new WeakHashMap<>();

	private Soldiers() {
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (source.getEntity() instanceof ServerPlayer player && MobRoles.of(victim) == Role.SOLDIER) {
				GRUDGES.computeIfAbsent(player, key -> new HashMap<>())
					.put(MobRoles.civilizationOf(victim), victim.level().getGameTime());
			}
		});
	}

	/** True if a soldier has no reason to attack this target. */
	public static boolean spares(LivingEntity soldier, LivingEntity target) {
		if (MobRoles.of(soldier) != Role.SOLDIER) {
			return false;
		}
		int civ = MobRoles.civilizationOf(soldier);
		if (target instanceof ServerPlayer player) {
			return !Standing.isEnemy(player, civ) && !holdsGrudge(player, civ);
		}
		Role role = MobRoles.of(target);
		return role != null && role.kind() == Role.Kind.CIVILIZED && !MobRoles.areEnemies(soldier, target);
	}

	private static boolean holdsGrudge(ServerPlayer player, int civ) {
		Long since = GRUDGES.getOrDefault(player, Map.of()).get(civ);
		return since != null && player.level().getGameTime() - since < GRUDGE_TICKS;
	}
}
