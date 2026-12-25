package io.github.gwmandrona.dfworlds.creature;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.husbandry.Cavalry;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.UUIDUtil;

/**
 * The risen dead and the animals of soldiers once kept their master under the same name, so the risen forgot theirs
 * when a world was loaded. Now each has a name of its own. What older saves hold is still told apart by how it was
 * written: numbers for the risen, text for the animals.
 */
final class OldMasters {
	private static final AttachmentType<Either<UUID, UUID>> MASTER =
		AttachmentRegistry.createPersistent(CreatureData.id("master"), Codec.either(UUIDUtil.CODEC, UUIDUtil.STRING_CODEC));

	private OldMasters() {
	}

	/** Has to come before everything else that looks at creatures as they are loaded. */
	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			Either<UUID, UUID> master = entity.removeAttached(MASTER);
			if (master != null) {
				master.ifLeft(id -> Necromancers.setMaster(entity, id)).ifRight(id -> Cavalry.setMaster(entity, id));
			}
		});
	}
}
