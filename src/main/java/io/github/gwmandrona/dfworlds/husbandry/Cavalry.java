package io.github.gwmandrona.dfworlds.husbandry;

import io.github.gwmandrona.dfworlds.creature.FollowLeaderGoal;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.Surrender;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.equine.Variant;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Riders and war dogs among the soldiers of the world. Which people brings what is in {@link Mounts}. */
public final class Cavalry {
	private static final int CHECK_TICKS = 20;
	/** Riderless animals run off once nobody is this near. */
	private static final double IN_SIGHT = 40;
	private static final double NEAR = 20;

	/** Whom it came with. Taken off once it is someone else's. */
	private static final AttachmentType<UUID> MASTER = AttachmentRegistry.createPersistent(Animals.id("war_master"), UUIDUtil.STRING_CODEC);

	private static final Set<Mob> LOADED = Collections.newSetFromMap(new WeakHashMap<>());

	private Cavalry() {
	}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof PathfinderMob mob && mob.hasAttached(MASTER)) {
				LOADED.add(mob);
				((MobAccessor) mob).dfworlds$goals().addGoal(6, new FollowLeaderGoal(mob, () -> mob.getTarget() == null && !mob.isVehicle() ? masterOf(mob) : null, 1, 1.3));
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % CHECK_TICKS == 0) {
				List.copyOf(LOADED).forEach(Cavalry::check);
			}
		});
	}

	public static void setMaster(Entity animal, UUID soldier) {
		animal.setAttached(MASTER, soldier);
	}

	private static LivingEntity masterOf(Mob mob) {
		UUID id = mob.getAttached(MASTER);
		return id != null && mob.level() instanceof ServerLevel level && level.getEntity(id) instanceof LivingEntity master && master.isAlive() ? master : null;
	}

	/** True for a war dog or bear whose master is dead or has given up. It has no heart for the fight any more. */
	public static boolean isAbandoned(Mob mob) {
		LivingEntity master = masterOf(mob);
		return isWarAnimal(mob) && (master == null || master instanceof Mob soldier && Surrender.hasSurrendered(soldier));
	}

	private static void check(Mob mob) {
		if (mob.isRemoved()) {
			LOADED.remove(mob);
			return;
		}
		if (mob.getFirstPassenger() instanceof Player || mob.isLeashed() || Animals.isTrained(mob)) {
			mob.removeAttached(MASTER);
			LOADED.remove(mob);
			return;
		}
		if (mob.getFirstPassenger() instanceof Mob rider && Surrender.hasSurrendered(rider)) {
			rider.stopRiding();
		}
		// Nobody can win over a dog like this, but a horse waits for a new rider.
		if (masterOf(mob) == null && mob.level().getNearestPlayer(mob, MobRoles.of(mob) == Role.WAR_ANIMAL ? NEAR : IN_SIGHT) == null) {
			mob.discard();
		}
	}

	/** True for an animal that came with a soldier. */
	public static boolean isWarAnimal(LivingEntity entity) {
		return entity.hasAttached(MASTER);
	}

	/**
	 * Gives a soldier an animal, if chance and the customs of their people want it.
	 *
	 * @param race  creature id, such as GOBLIN
	 * @param rides false where a rider would get stuck, such as between the walls of a fortress
	 * @return the animal, or null
	 */
	public static Mob equip(ServerLevel level, Mob soldier, int civId, String race, boolean rides) {
		if (soldier == null || !level.getGameRules().get(WorldSettings.WAR_ANIMALS)) {
			return null;
		}
		Mounts kind = Mounts.of(race, level.getRandom().nextDouble());
		return kind == null || kind.isRidden() && !rides ? null : bring(level, soldier, civId, kind);
	}

	static Mob bring(ServerLevel level, Mob soldier, int civId, Mounts kind) {
		BlockPos pos = soldier.blockPosition();
		Mob animal = switch (kind) {
			case HORSE, UNICORN -> horse(level, pos, kind == Mounts.UNICORN);
			case BEAK_DOG -> Animals.create(level, pos, Species.BEAK_DOG);
			case WAR_BEAR -> fighter(EntityTypes.POLAR_BEAR.create(level, null, pos, EntitySpawnReason.EVENT, false, false), 34, 7);
			case WAR_DOG -> fighter(EntityTypes.WOLF.create(level, null, pos, EntitySpawnReason.EVENT, false, false), 20, 5);
		};
		if (animal == null) {
			return null;
		}
		MobRoles.serve(animal, civId);
		setMaster(animal, soldier.getUUID());
		animal.setPersistenceRequired();
		animal.snapTo(soldier.getX(), soldier.getY(), soldier.getZ(), soldier.getYRot(), 0);
		if (kind != Mounts.HORSE) {
			animal.setCustomName(Component.literal(kind.title()));
		}
		if (!level.addFreshEntity(animal)) {
			return null;
		}
		if (kind.isRidden()) {
			soldier.startRiding(animal, true, false);
		}
		return animal;
	}

	private static Mob horse(ServerLevel level, BlockPos pos, boolean unicorn) {
		Horse horse = EntityTypes.HORSE.create(level, null, pos, EntitySpawnReason.EVENT, false, false);
		if (horse == null) {
			return null;
		}
		horse.setBaby(false);
		if (unicorn) {
			horse.setComponent(DataComponents.HORSE_VARIANT, Variant.WHITE);
		}
		// Broken in, but it belongs to no player: whoever wins it can ride it.
		horse.setTamed(true);
		horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
		return horse;
	}

	private static Mob fighter(Mob animal, double health, double damage) {
		if (animal != null) {
			animal.setBaby(false);
			MobRoles.trainForWar(animal);
			Animals.base(animal, Attributes.MAX_HEALTH, health);
			Animals.base(animal, Attributes.ATTACK_DAMAGE, damage);
			animal.setHealth(animal.getMaxHealth());
		}
		return animal;
	}
}
