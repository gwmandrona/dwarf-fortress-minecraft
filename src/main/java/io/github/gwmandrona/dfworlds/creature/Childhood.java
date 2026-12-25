package io.github.gwmandrona.dfworlds.creature;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;

/** Children have no part in any fight: nobody goes after them, and nothing in the game can hurt them. */
public final class Childhood {
	private Childhood() {
	}

	static void init() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) -> !isChild(victim) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
	}

	/** True for the children of townspeople in a Dwarf Fortress world. Other worlds stay as Minecraft made them. */
	public static boolean isChild(LivingEntity entity) {
		return entity instanceof Villager villager && villager.isBaby() && villager.level() instanceof ServerLevel level && CreatureModule.isDfLevel(level);
	}
}
