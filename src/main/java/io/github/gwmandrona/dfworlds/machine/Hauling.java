package io.github.gwmandrona.dfworlds.machine;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.phys.Vec3;

/** Carts that a hauling stop sent off. They keep their pace without powered rails, uphill too, until the next stop. */
final class Hauling {
	private static final double PACE = 0.36;
	/** Longer than any track that anyone builds. */
	private static final int LONGEST_WAY = 6000;
	/** A cart that has not moved for so long has met something it cannot pass. */
	private static final double CRAWL = 0.02;
	private static final int STUCK = 60;

	/** Ticks left. */
	private static final AttachmentType<Integer> TICKS = AttachmentRegistry.createPersistent(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "hauling"), Codec.INT);

	private static final Set<AbstractMinecart> CARTS = Collections.newSetFromMap(new WeakHashMap<>());

	private Hauling() {
	}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof AbstractMinecart cart && cart.hasAttached(TICKS)) CARTS.add(cart);
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof AbstractMinecart cart) CARTS.remove(cart);
		});
	}

	static boolean isUnderWay(AbstractMinecart cart) {
		return cart.hasAttached(TICKS);
	}

	static void begin(AbstractMinecart cart, Direction way) {
		cart.setAttached(TICKS, LONGEST_WAY);
		cart.setDeltaMovement(way.getStepX() * PACE, 0, way.getStepZ() * PACE);
		CARTS.add(cart);
	}

	static void end(AbstractMinecart cart) {
		cart.removeAttached(TICKS);
		CARTS.remove(cart);
	}

	static void tick() {
		if (CARTS.isEmpty()) return;
		for (AbstractMinecart cart : List.copyOf(CARTS)) {
			int left = cart.getAttachedOrElse(TICKS, 0) - 1;
			Vec3 motion = cart.getDeltaMovement();
			double pace = motion.horizontalDistance();
			boolean stuck = cart.position().distanceToSqr(cart.xo, cart.yo, cart.zo) < CRAWL * CRAWL;
			if (left <= 0 || pace < 1.0E-4) {
				end(cart);
				continue;
			}
			// Someone in the way holds it up, but does not turn it around.
			cart.setAttached(TICKS, stuck ? Math.min(left, LONGEST_WAY) - LONGEST_WAY / STUCK : left);
			if (cart.isOnRails() && pace < PACE) cart.setDeltaMovement(motion.x / pace * PACE, motion.y, motion.z / pace * PACE);
		}
	}
}
