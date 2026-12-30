package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.creature.Companions;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.phys.AABB;

/** Who follows a player on board: companions, pets that do not sit, and animals on a leash. */
final class Party {
	private Party() {}

	static List<Mob> of(ServerPlayer player, AABB within) {
		return player.level().getEntitiesOfClass(Mob.class, within, mob -> mob.isAlive() && !mob.isPassenger() && follows(mob, player));
	}

	private static boolean follows(Mob mob, ServerPlayer player) {
		if (mob.getLeashHolder() == player) return true;
		if (mob instanceof TamableAnimal pet) return pet.isTame() && pet.isOwnedBy(player) && !pet.isOrderedToSit();
		return Companions.isCompanionOf(mob, player) && !Companions.isWaiting((LivingEntity) mob);
	}
}
