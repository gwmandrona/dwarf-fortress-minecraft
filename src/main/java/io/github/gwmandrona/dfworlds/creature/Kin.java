package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.embark.Origins;
import io.github.gwmandrona.dfworlds.embark.Peoples;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Goblins attack every player, except one who comes from their own people or from one they are at peace with. */
public final class Kin {
	private Kin() {
	}

	/** True if a goblin or troll has no reason to attack this target. */
	public static boolean spares(LivingEntity goblin, LivingEntity target) {
		Role role = MobRoles.of(goblin);
		if (role == null || !role.isGoblinSide() || !(target instanceof ServerPlayer player)) {
			return false;
		}
		int civ = MobRoles.civilizationOf(goblin);
		return Origins.of(player).filter(origin -> !Standing.isEnemy(player, civ) && !Soldiers.holdsGrudge(player, civ)
			&& !Allegiance.areEnemies(new Allegiance.Member(role, civ), new Allegiance.Member(Peoples.roleOf(origin.race()), origin.civId()),
				ExportedWorld.of(player.level()).relations())).isPresent();
	}
}
