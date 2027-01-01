package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.embark.Origins;
import io.github.gwmandrona.dfworlds.embark.Peoples;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.story.StoryModule;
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
		return spares(role, MobRoles.civilizationOf(goblin), player);
	}

	/** True if the people of this civilization attack the player on sight. */
	public static boolean isHostile(ServerPlayer player, int civ) {
		Entity people = ExportedWorld.of(player.level()).world().entity(civ);
		return Standing.isEnemy(player, civ)
			|| people != null && people.race().equalsIgnoreCase("GOBLIN") && !spares(Role.GOBLIN, civ, player);
	}

	private static boolean spares(Role role, int civ, ServerPlayer player) {
		if (StoryModule.serves(player, civ)) return !Standing.isEnemy(player, civ);
		return Origins.of(player).filter(origin -> !Standing.isEnemy(player, civ) && !Soldiers.holdsGrudge(player, civ) && !Challenge.isFighting(player, civ)
			&& !Allegiance.areEnemies(new Allegiance.Member(role, civ), new Allegiance.Member(Peoples.roleOf(origin.race()), origin.civId()),
				ExportedWorld.of(player.level()).relations())).isPresent();
	}
}
