package io.github.gwmandrona.dfworlds.creature;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.ToIntFunction;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Whom soldiers fight. Their bodies belong to mobs that attack every player and villager, so this holds them back. */
public final class Soldiers {
	/** Fighters forget a player who hit one of them two minutes after the last blow. */
	private static final int GRUDGE_TICKS = 2400;

	/** For each player, the civilizations whose fighters they hit lately, and when. */
	private static final Map<ServerPlayer, Map<Integer, Long>> GRUDGES = new WeakHashMap<>();

	/**
	 * A player's word to fight for an army.
	 *
	 * @param civ its civilization, whose fighters leave the player alone
	 * @param foe the one it fights, whose fighters do not
	 */
	public record Pledge(int civ, int foe) {
	}

	/** Those who have given their word and are with their army now. */
	private static Map<UUID, List<Pledge>> pledges = Map.of();

	private Soldiers() {
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (source.getEntity() instanceof ServerPlayer player && isFighter(MobRoles.of(victim))
					&& !isComrade(victim, player)) {
				GRUDGES.computeIfAbsent(player, key -> new HashMap<>())
					.put(MobRoles.civilizationOf(victim), victim.level().getGameTime());
			}
		});
	}

	/** True if a soldier has no reason to attack this target. */
	public static boolean spares(LivingEntity soldier, LivingEntity target) {
		Role own = MobRoles.of(soldier);
		if (own != Role.SOLDIER && own != Role.WAR_ANIMAL && own != Role.GUARD) {
			return false;
		}
		int civ = MobRoles.civilizationOf(soldier);
		if (target instanceof ServerPlayer player) {
			if (isFoe(player, civ)) {
				return false;
			}
			// Nobody can answer for those who belong to no people.
			return civ == Allegiance.NO_CIV ? own != Role.GUARD && !holdsGrudge(player, civ) : Challenge.holdsBack(soldier, player);
		}
		Role role = MobRoles.of(target);
		return role != null && role.kind() == Role.Kind.CIVILIZED && !MobRoles.areEnemies(soldier, target);
	}

	/** Replaces every pledge. Not saved, so call it often. */
	public static void pledge(Map<UUID, List<Pledge>> current) {
		pledges = Map.copyOf(current);
	}

	/** True if they fight in the same army, so that a stray blow between them does not matter. */
	public static boolean isComrade(LivingEntity soldier, LivingEntity target) {
		return target instanceof ServerPlayer player && isFighter(MobRoles.of(soldier)) && has(player, MobRoles.civilizationOf(soldier), Pledge::civ);
	}

	/** True if the player fights in an army against this civilization now. */
	public static boolean isFoe(ServerPlayer player, int civ) {
		return has(player, civ, Pledge::foe);
	}

	private static boolean has(ServerPlayer player, int civ, ToIntFunction<Pledge> side) {
		List<Pledge> given = pledges.getOrDefault(player.getUUID(), List.of());
		return !given.isEmpty() && civ != Allegiance.NO_CIV && given.stream().anyMatch(p -> side.applyAsInt(p) == Standing.peopleOf(player.level(), civ));
	}

	private static boolean isFighter(Role role) {
		return role != null && (role == Role.SOLDIER || role == Role.WAR_ANIMAL || role == Role.GUARD || role.isGoblinSide());
	}

	/** True if the player hit one of this civilization's fighters lately. */
	static boolean holdsGrudge(ServerPlayer player, int civ) {
		Long since = GRUDGES.getOrDefault(player, Map.of()).get(civ);
		return since != null && player.level().getGameTime() - since < GRUDGE_TICKS;
	}
}
