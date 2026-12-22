package io.github.gwmandrona.dfworlds.creature;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.item.ItemStack;

/** Small piglins that steal from players and run. They never fight. */
public final class Kobolds {
	private static final double HEIGHT = 0.6;

	private Kobolds() {
	}

	/** Spawns a kobold, or returns null if Minecraft refuses the spawn. */
	public static Mob spawn(ServerLevel level, BlockPos pos) {
		Piglin kobold = EntityTypes.PIGLIN.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (kobold == null) {
			return null;
		}
		kobold.setAttached(CreatureData.ROLE, Role.KOBOLD);
		kobold.setBaby(false);
		kobold.setImmuneToZombification(true);
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			kobold.setItemSlot(slot, ItemStack.EMPTY);
		}
		MobRoles.setHeight(kobold, HEIGHT);
		kobold.setCustomName(Component.literal("Kobold"));
		return level.addFreshEntity(kobold) ? kobold : null;
	}
}
