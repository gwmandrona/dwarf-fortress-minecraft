package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** What a ballista shoots: an arrow as long as a spear. */
public final class Bolt extends AbstractArrow {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "ballista_bolt"));
	public static final EntityType<Bolt> TYPE = EntityType.Builder.<Bolt>of(Bolt::new, MobCategory.MISC).sized(0.5F, 0.5F).clientTrackingRange(8).updateInterval(2).build(KEY);
	/** What it does to a ship. */
	static final float HULL_DAMAGE = 16;
	static final float SPEED = 2.6F;
	/** Times the speed. */
	private static final double DAMAGE = 6.5;

	private Bolt(EntityType<Bolt> type, Level level) { super(type, level); }

	static void init() { Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY, TYPE); }

	static void shoot(ServerLevel level, Entity gunner, Vec3 from, Vec3 way, float spread) {
		Bolt bolt = new Bolt(TYPE, level);
		bolt.setOwner(gunner);
		bolt.setPos(from);
		bolt.setBaseDamage(DAMAGE);
		bolt.pickup = gunner instanceof net.minecraft.world.entity.player.Player ? Pickup.ALLOWED : Pickup.DISALLOWED;
		bolt.shoot(way.x, way.y, way.z, SPEED, spread);
		level.addFreshEntity(bolt);
		level.playSound(null, from.x, from.y, from.z, SoundEvents.CROSSBOW_SHOOT, SoundSource.NEUTRAL, 2, 0.5F);
	}

	@Override
	protected ItemStack getDefaultPickupItem() { return new ItemStack(ShipBlocks.BOLT); }
}
