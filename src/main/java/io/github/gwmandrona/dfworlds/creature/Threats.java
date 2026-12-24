package io.github.gwmandrona.dfworlds.creature;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;

/** Tells a player's enemies from everyone else. */
public final class Threats {
	private Threats() {
	}

	/** True if the mob is after the player, or would be once it noticed them. */
	public static boolean threatens(Mob mob, ServerPlayer player) {
		if (mob.getTarget() == player) {
			return true;
		}
		// Those who surrendered, and those at peace with the player, cannot attack them.
		if (!mob.canAttack(player)) {
			return false;
		}
		return switch (MobRoles.of(mob)) {
			case null -> mob instanceof Enemy && !(mob instanceof NeutralMob);
			case GOBLIN, BANDIT, TROLL, UNDEAD, BEAST, KOBOLD, SOLDIER, WAR_ANIMAL, TRIBESMAN -> true;
			case GUARD -> Standing.isEnemy(player, MobRoles.civilizationOf(mob));
			case CITIZEN, PREDATOR, GRAZER -> false;
		};
	}
}
