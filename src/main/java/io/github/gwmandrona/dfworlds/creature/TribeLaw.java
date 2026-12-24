package io.github.gwmandrona.dfworlds.creature;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Whom a tribe of the caverns fights. The code of the caverns knows, and says so here. */
public final class TribeLaw {
	/** What tribes think of players. */
	public interface Opinion {
		/** True if this tribe would attack the player on sight. */
		boolean isEnemy(ServerPlayer player, String tribe);

		/** True if this tribe would fight for the player. */
		boolean isFriend(ServerPlayer player, String tribe);
	}

	private static Opinion opinion = new Opinion() {
		@Override
		public boolean isEnemy(ServerPlayer player, String tribe) {
			return false;
		}

		@Override
		public boolean isFriend(ServerPlayer player, String tribe) {
			return false;
		}
	};

	private TribeLaw() {
	}

	public static void setOpinion(Opinion theirs) {
		opinion = theirs;
	}

	public static boolean isFriend(ServerPlayer player, String tribe) {
		return opinion.isFriend(player, tribe);
	}

	/** True if one of a tribe has no reason to attack this target. Their bodies belong to mobs that attack every player and villager. */
	public static boolean spares(LivingEntity tribesman, LivingEntity target) {
		String tribe = MobRoles.of(tribesman) == Role.TRIBESMAN ? CavernBodies.tribeOf(tribesman) : null;
		if (tribe == null) {
			return false;
		}
		if (target instanceof ServerPlayer player) {
			return !opinion.isEnemy(player, tribe);
		}
		Role role = MobRoles.of(target);
		return role == Role.TRIBESMAN || role != null && role.kind() == Role.Kind.CIVILIZED;
	}
}
