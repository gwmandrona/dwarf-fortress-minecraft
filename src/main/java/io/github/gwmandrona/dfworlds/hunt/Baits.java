package io.github.gwmandrona.dfworlds.hunt;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.BehaviorUtils;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Bait on the ground, and the beasts that come to it. One that eats sees and hears nothing until somebody hurts it. */
public final class Baits {
	private static final double SMELL = 40, REACH = 1.6;
	/** How many come to one bait at a time. */
	private static final int GUESTS = 3;
	public static final int MEAL = 160;
	private static final int FULL = 2_400, STARTLED = 5, EVERY = 10;

	private static final class Meal {
		private final ItemEntity bait;
		private long until;
		private boolean startled;

		private Meal(ItemEntity bait, long until) {
			this.bait = bait;
			this.until = until;
		}
	}

	private static final Map<Mob, Meal> MEALS = new WeakHashMap<>();
	/** Those who just ate, and when they are hungry again. */
	private static final Map<Mob, Long> FED = new WeakHashMap<>();
	private static final Map<ServerLevel, List<ItemEntity>> LYING = new WeakHashMap<>();

	private Baits() {}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof ItemEntity lying && lying.getItem().getItem() instanceof BaitItem) LYING.computeIfAbsent(level, l -> new ArrayList<>()).add(lying);
		});
	}

	/** Puts it where nobody can pick it up any more. It rots away like everything that lies around. */
	static ItemEntity lay(ServerLevel level, Vec3 at, ItemStack bait) {
		ItemEntity lying = new ItemEntity(level, at.x, at.y + 0.05, at.z, bait, 0, 0, 0);
		lying.setNeverPickUp();
		level.addFreshEntity(lying);
		return lying;
	}

	static boolean isEating(Mob beast) { return MEALS.containsKey(beast); }

	/** Something hurt it. The next blow may still catch it by surprise, the one after that will not. */
	static void disturb(Mob beast) {
		Meal meal = MEALS.get(beast);
		if (meal == null || meal.startled) return;
		meal.startled = true;
		meal.until = beast.level().getGameTime() + STARTLED;
		FED.put(beast, beast.level().getGameTime() + FULL);
	}

	static void tick(ServerLevel level) {
		long now = level.getGameTime();
		MEALS.entrySet().removeIf(each -> each.getKey().level() == level && !eat(level, each.getKey(), each.getValue(), now));
		List<ItemEntity> lying = LYING.get(level);
		if (lying == null || now % EVERY != 0) return;
		lying.removeIf(ItemEntity::isRemoved);
		for (ItemEntity bait : lying) if (bait.hasPickUpDelay() && level.isPositionEntityTicking(bait.blockPosition())) call(level, bait, now);
	}

	private static void call(ServerLevel level, ItemEntity bait, long now) {
		if (!(bait.getItem().getItem() instanceof BaitItem kind)) return;
		level.getEntitiesOfClass(Mob.class, bait.getBoundingBox().inflate(SMELL, SMELL / 3, SMELL), beast -> beast.isAlive() && beast.getTarget() == null && !isEating(beast) && FED.getOrDefault(beast, 0L) <= now
				&& Quarries.of(beast) instanceof Species species && species.diet() == kind.diet())
			.stream().sorted(Comparator.comparingDouble(bait::distanceToSqr)).limit(GUESTS).forEach(beast -> {
				if (beast.distanceTo(bait) - beast.getBbWidth() / 2 <= REACH) {
					MEALS.put(beast, new Meal(bait, now + MEAL));
					return;
				}
				beast.getNavigation().moveTo(bait.getX(), bait.getY(), bait.getZ(), 1);
				// Some have no goals but a mind of their own.
				BehaviorUtils.setWalkAndLookTargetMemories(beast, bait.blockPosition(), 1, 1);
			});
	}

	/** @return false once it is over */
	private static boolean eat(ServerLevel level, Mob beast, Meal meal, long now) {
		if (!beast.isAlive()) return false;
		if (meal.startled) return now < meal.until;
		if (meal.bait.isRemoved()) return false;
		if (now >= meal.until) {
			FED.put(beast, now + FULL);
			meal.bait.discard();
			beast.heal(2);
			return false;
		}
		beast.setTarget(null);
		beast.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
		beast.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		beast.getNavigation().stop();
		beast.getLookControl().setLookAt(meal.bait);
		if (now % 12 == 0) {
			level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, meal.bait.getItem().getItem()), meal.bait.getX(), meal.bait.getY() + 0.3, meal.bait.getZ(), 5, 0.1, 0.1, 0.1, 0.04);
			level.playSound(null, beast.blockPosition(), SoundEvents.GENERIC_EAT.value(), SoundSource.NEUTRAL, 0.7F, 0.7F);
		}
		return true;
	}
}
