package io.github.gwmandrona.dfworlds.alchemy;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Oils on weapons, and on the arrows that leave a coated bow. */
final class ItemCoats {
	private static final AttachmentType<Vial> ON_ARROW = AttachmentRegistry.createPersistent(Alchemy.id("coated"), Vial.CODEC);

	private ItemCoats() {}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (!(entity instanceof AbstractArrow arrow) || arrow.tickCount > 0 || arrow.hasAttached(ON_ARROW) || !(arrow.getOwner() instanceof LivingEntity archer)) return;
			for (InteractionHand hand : InteractionHand.values()) {
				ItemStack bow = archer.getItemInHand(hand);
				if ((bow.is(Items.BOW) || bow.is(Items.CROSSBOW)) && bow.has(Vial.COATING)) {
					arrow.setAttached(ON_ARROW, bow.get(Vial.COATING));
					wear(bow);
					return;
				}
			}
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (!blocked && source.getDirectEntity() instanceof AbstractArrow arrow && arrow.hasAttached(ON_ARROW) && victim.level() instanceof ServerLevel level) {
				Brewing.harm(level, arrow.getOwner() instanceof LivingEntity archer ? archer : null, victim, arrow.getAttached(ON_ARROW));
			}
		});
	}

	private static void wear(ItemStack weapon) {
		Vial left = weapon.get(Vial.COATING).used();
		if (left.hits() <= 0) weapon.remove(Vial.COATING);
		else weapon.set(Vial.COATING, left);
	}

	/** Somebody hit somebody else with what they hold. */
	static void struck(ServerLevel level, LivingEntity attacker, LivingEntity victim) {
		ItemStack weapon = attacker.getMainHandItem();
		Vial oil = weapon.get(Vial.COATING);
		if (oil == null || weapon.is(Items.BOW) || weapon.is(Items.CROSSBOW)) return;
		wear(weapon);
		Brewing.harm(level, attacker, victim, oil);
		if (oil.brew().is(Temper.SPREADING)) {
			level.getEntitiesOfClass(LivingEntity.class, victim.getBoundingBox().inflate(2.5), other -> other != victim && other != attacker && Brewing.isFairGame(attacker, other))
				.forEach(other -> Brewing.harm(level, attacker, other, oil));
		}
	}
}
