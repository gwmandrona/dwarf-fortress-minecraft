package io.github.gwmandrona.dfworlds.creature;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;

/** Orders to walk somewhere, such as into the town being raided. Saved with the mob. */
public final class March {
	static final AttachmentType<BlockPos> DESTINATION =
		AttachmentRegistry.createPersistent(CreatureData.id("march"), BlockPos.CODEC);

	private March() {
	}

	/** Loads the class, which registers its data. */
	static void init() {
	}

	/**
	 * Sends a fighting mob to a place, over any distance while its chunks are loaded. It stops for enemies it meets and goes
	 * on after the fight. Townspeople, grazers and kobolds do not take orders.
	 */
	public static void sendTo(Mob mob, BlockPos destination) {
		mob.setAttached(DESTINATION, destination.immutable());
	}

	/** True until the mob arrives. */
	public static boolean isMarching(Mob mob) {
		return mob.hasAttached(DESTINATION);
	}
}
