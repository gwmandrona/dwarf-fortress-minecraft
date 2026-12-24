package io.github.gwmandrona.dfworlds.creature;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.illager.Evoker;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Evokers are necromancers: whoever dies near one gets up again, and their spell calls skeletons in place of vexes. */
public final class Necromancy {
	private static final double RANGE = 24;
	private static final int MOST_SERVANTS = 6;
	private static final int RISE_AFTER_TICKS = 40;

	private record Corpse(ServerLevel level, BlockPos pos, EntityType<? extends Mob> body, String name, double height, long risesAt) {
	}

	private static final List<Corpse> CORPSES = new ArrayList<>();

	private Necromancy() {
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((victim, source) -> {
			// A villager killed by a zombie already turns into one in vanilla.
			if (victim.level() instanceof ServerLevel level && CreatureModule.isDfLevel(level) && isPerson(victim)
					&& !(source.getEntity() instanceof Zombie) && hasNecromancerNear(victim)) {
				String name = victim instanceof Player || victim.hasCustomName() ? victim.getName().getString() : "";
				CORPSES.add(new Corpse(level, victim.blockPosition(),
					bodyOf(victim),
					name, victim.getScale(), level.getGameTime() + RISE_AFTER_TICKS));
			}
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (!CORPSES.isEmpty()) {
				List<Corpse> rising = CORPSES.stream().filter(c -> c.level() == level && c.risesAt() <= level.getGameTime()).toList();
				CORPSES.removeAll(rising);
				rising.forEach(Necromancy::raise);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> CORPSES.clear());
	}

	public static boolean canCallMore(Evoker necromancer) {
		return necromancer.level().getEntitiesOfClass(Mob.class, necromancer.getBoundingBox().inflate(RANGE),
			mob -> mob != necromancer && mob.isAlive() && MobRoles.of(mob) == Role.UNDEAD).size() < MOST_SERVANTS;
	}

	/** The necromancer's spell. */
	public static void callSkeletons(Evoker necromancer) {
		ServerLevel level = (ServerLevel) necromancer.level();
		for (int i = 0; i < 2; i++) {
			BlockPos pos = necromancer.blockPosition().offset(level.getRandom().nextInt(5) - 2, 0, level.getRandom().nextInt(5) - 2);
			Mob skeleton = rise(level, level.isEmptyBlock(pos) ? pos : necromancer.blockPosition(), EntityTypes.SKELETON, "", 1, mob -> { });
			if (skeleton != null) {
				skeleton.setTarget(necromancer.getTarget());
			}
		}
	}

	static EntityType<? extends Mob> bodyOf(LivingEntity victim) {
		return MobRoles.of(victim) == Role.CITIZEN ? EntityTypes.ZOMBIE_VILLAGER : EntityTypes.ZOMBIE;
	}

	static boolean isPerson(LivingEntity entity) {
		Role role = MobRoles.of(entity);
		return entity instanceof Player || role != null && role.kind() == Role.Kind.CIVILIZED && role != Role.GUARD;
	}

	private static boolean hasNecromancerNear(LivingEntity victim) {
		return !victim.level().getEntitiesOfClass(Evoker.class, victim.getBoundingBox().inflate(RANGE),
			evoker -> evoker.isAlive() && canCallMore(evoker)).isEmpty();
	}

	private static void raise(Corpse corpse) {
		rise(corpse.level(), corpse.pos(), corpse.body(), corpse.name(), corpse.height(), mob -> { });
	}

	/** @param name of the person this was, or an empty string */
	static Mob rise(ServerLevel level, BlockPos pos, EntityType<? extends Mob> body, String name, double height, Consumer<Mob> before) {
		Mob risen = body.create(level, null, pos, EntitySpawnReason.MOB_SUMMONED, false, false);
		if (risen == null) {
			return null;
		}
		if (risen instanceof Zombie zombie) {
			zombie.setBaby(false);
		}
		risen.getAttribute(Attributes.SCALE).setBaseValue(height);
		if (!name.isEmpty()) {
			risen.setCustomName(Component.literal(name + ", risen"));
		}
		// Keeps a necromancer's servants from burning up by day.
		risen.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
		risen.setDropChance(EquipmentSlot.HEAD, 0);
		// Whose they are has to be known before they enter the level, because their goals are chosen then.
		before.accept(risen);
		return level.addFreshEntity(risen) ? risen : null;
	}
}
