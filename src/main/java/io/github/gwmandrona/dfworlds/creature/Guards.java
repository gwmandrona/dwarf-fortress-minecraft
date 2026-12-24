package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;

/** Settlers who guard a player's fortress. They live like the others until an enemy comes in sight, and then they fight. */
public final class Guards {
	private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
	private static final List<String> WANTED = List.of("iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots");
	private static final double RUN = 0.75;
	/** Below this share of their health, guards run like everyone else. */
	private static final double RETREAT_HEALTH = 0.25;

	private static final AttachmentType<Boolean> GUARD = AttachmentRegistry.createPersistent(CreatureData.id("guard"), Codec.BOOL);

	private Guards() {
	}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Villager villager && isGuard(villager)) {
				addGoals(villager);
				Companions.updateWeaponBonus(villager);
			}
		});
	}

	public static boolean isGuard(LivingEntity entity) {
		return entity.hasAttached(GUARD);
	}

	/** True while a guard has someone to fight, and no time for anything else. */
	public static boolean isFighting(Villager villager) {
		return isOnDuty(villager) && villager.getTarget() != null && canFight(villager);
	}

	/** Those who travel with a player fight as companions do. */
	private static boolean isOnDuty(Villager villager) {
		return isGuard(villager) && !Companions.isTravelling(villager) && !villager.isBaby();
	}

	private static boolean canFight(Villager villager) {
		return villager.getHealth() > villager.getMaxHealth() * RETREAT_HEALTH;
	}

	public static void enlist(Villager villager, HistoricalFigure figure) {
		if (isGuard(villager)) {
			return;
		}
		villager.setAttached(GUARD, true);
		if (!villager.hasAttached(CreatureData.SKILLS)) {
			villager.setAttached(CreatureData.SKILLS, SkillSheet.of(figure));
		}
		addGoals(villager);
	}

	/** Ends their service. Gives back what they were lent. */
	public static List<ItemStack> dismiss(Villager villager) {
		List<ItemStack> lent = new ArrayList<>();
		if (!isGuard(villager)) {
			return lent;
		}
		villager.removeAttached(GUARD);
		// A companion's gear is their leader's.
		if (Companions.isTravelling(villager)) {
			return lent;
		}
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			ItemStack held = villager.getItemBySlot(slot);
			if (held.isEmpty()) continue;
			if (Companions.isLent(villager, slot)) lent.add(held.copy());
			villager.setItemSlot(slot, ItemStack.EMPTY);
			villager.setDropChance(slot, 0);
		}
		villager.setTarget(null);
		villager.setAggressive(false);
		Companions.updateWeaponBonus(villager);
		return lent;
	}

	/** Fills what a guard lacks from the stores. Whoever finds no weapon there makes do with a stone sword. */
	public static void equip(Villager guard, Function<Predicate<ItemStack>, ItemStack> stores) {
		if (!isOnDuty(guard)) {
			return;
		}
		if (guard.getMainHandItem().isEmpty() || !Companions.isLent(guard, EquipmentSlot.MAINHAND)) {
			ItemStack weapon = stores.apply(Guards::isWeapon);
			if (!weapon.isEmpty()) {
				lend(guard, EquipmentSlot.MAINHAND, weapon);
			} else if (!isWeapon(guard.getMainHandItem())) {
				guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_SWORD));
				guard.setDropChance(EquipmentSlot.MAINHAND, 0);
			}
		}
		for (EquipmentSlot slot : ARMOR) {
			if (!guard.getItemBySlot(slot).isEmpty()) continue;
			ItemStack armor = stores.apply(stack -> {
				Equippable wearable = stack.get(DataComponents.EQUIPPABLE);
				// Not a pumpkin.
				return wearable != null && wearable.slot() == slot && stack.getMaxDamage() > 0;
			});
			if (!armor.isEmpty()) lend(guard, slot, armor);
		}
		Companions.updateWeaponBonus(guard);
	}

	private static boolean isWeapon(ItemStack stack) {
		return PlayerSkills.weaponSkill(stack) != null || ShootGoal.isBow(stack);
	}

	private static void lend(Villager guard, EquipmentSlot slot, ItemStack item) {
		guard.setItemSlot(slot, item);
		guard.setGuaranteedDrop(slot);
	}

	/** What a smith could make for this guard, as item ids without the namespace. */
	public static List<String> lacks(Villager guard) {
		List<String> lacks = new ArrayList<>();
		if (!Companions.isLent(guard, EquipmentSlot.MAINHAND)) lacks.add("iron_sword");
		for (int i = 0; i < ARMOR.size(); i++) {
			if (guard.getItemBySlot(ARMOR.get(i)).isEmpty()) lacks.add(WANTED.get(i));
		}
		return lacks;
	}

	/** Sends a guard after an enemy they may not see yet. */
	public static void alarm(Villager guard, Mob enemy) {
		if (isOnDuty(guard) && canFight(guard) && guard.getTarget() == null) {
			guard.setTarget(enemy);
			wake(guard);
		}
	}

	private static void wake(Villager guard) {
		if (guard.isSleeping()) {
			guard.stopSleeping();
		}
	}

	private static boolean shouldFight(Villager guard, LivingEntity target) {
		if (target instanceof Creeper && !ShootGoal.isShooter(guard)) {
			return false;
		}
		return MobRoles.areEnemies(guard, target)
			|| target instanceof Mob mob && mob.getTarget() instanceof AbstractVillager victim && MobRoles.civilizationOf(victim) == MobRoles.civilizationOf(guard);
	}

	private static void addGoals(Villager villager) {
		GoalSelector goals = ((MobAccessor) villager).dfworlds$goals();
		if (goals.getAvailableGoals().stream().anyMatch(wrapped -> wrapped.getGoal() instanceof Strike)) {
			return;
		}
		goals.addGoal(1, new OpenDoorGoal(villager, true) {
			@Override
			public boolean canUse() {
				return isFighting(villager) && super.canUse();
			}
		});
		goals.addGoal(3, new ShootGoal(villager, RUN) {
			@Override
			public boolean canUse() {
				return isFighting(villager) && super.canUse();
			}
		});
		goals.addGoal(3, new Strike(villager));
		((MobAccessor) villager).dfworlds$targets().addGoal(1, new NearestAttackableTargetGoal<>(villager, Mob.class, 5, true, false,
				(target, level) -> shouldFight(villager, target)) {
			@Override
			public boolean canUse() {
				return isOnDuty(villager) && canFight(villager) && super.canUse();
			}

			@Override
			public boolean canContinueToUse() {
				return isOnDuty(villager) && canFight(villager) && super.canContinueToUse();
			}

			@Override
			public void start() {
				super.start();
				wake(villager);
			}
		});
	}

	private static final class Strike extends MeleeAttackGoal {
		private final Villager guard;

		Strike(Villager guard) {
			super(guard, RUN, true);
			this.guard = guard;
		}

		@Override
		public boolean canUse() {
			return isFighting(guard) && !ShootGoal.isShooter(guard) && super.canUse();
		}

		@Override
		public boolean canContinueToUse() {
			return isFighting(guard) && !ShootGoal.isShooter(guard) && super.canContinueToUse();
		}
	}
}
