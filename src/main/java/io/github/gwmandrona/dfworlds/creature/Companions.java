package io.github.gwmandrona.dfworlds.creature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.gwmandrona.dfworlds.creature.mixin.MobAccessor;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.society.Regard;
import io.github.gwmandrona.dfworlds.society.Society;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.equipment.Equippable;

/** Named townspeople who travel with a player. They keep their villager's body, but follow, fight and learn. */
public final class Companions {
	/** @param home where they joined, and where they go back to */
	record Bond(UUID leader, boolean waiting, BlockPos home) {
		static final Codec<Bond> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			UUIDUtil.STRING_CODEC.fieldOf("leader").forGetter(Bond::leader),
			Codec.BOOL.fieldOf("waiting").forGetter(Bond::waiting),
			BlockPos.CODEC.fieldOf("home").forGetter(Bond::home)
		).apply(instance, Bond::new));
	}

	private static final AttachmentType<Bond> BOND =
		AttachmentRegistry.createPersistent(CreatureData.id("companion"), Bond.CODEC);
	/** Set on a former companion until it is back home. */
	static final AttachmentType<BlockPos> GOING_HOME =
		AttachmentRegistry.createPersistent(CreatureData.id("going_home"), BlockPos.CODEC);

	private Companions() {
	}

	static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Villager villager && (isTravelling(villager) || villager.hasAttached(GOING_HOME))) {
				if (isTravelling(villager) && !isCompanion(level, NamedCreatures.figureId(villager))) {
					// Whoever they followed is gone for good.
					part(villager);
				}
				addGoals(villager);
				updateWeaponBonus(villager);
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			if (entity instanceof Villager villager && isTravelling(villager)) {
				see(villager);
			}
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((victim, source, amount) ->
			// The sweep of a sword should not hurt friends.
			!(source.getEntity() instanceof ServerPlayer player && isCompanionOf(victim, player))
				&& !(source.getEntity() instanceof Villager fighter && isFighter(fighter) && isFriend(fighter, victim)));
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> {
			if (taken > 0 && source.getEntity() instanceof Villager fighter && isFighter(fighter)) {
				learn(fighter, source.getDirectEntity() instanceof AbstractArrow);
			}
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Villager villager && villager.level() instanceof ServerLevel level && isTravelling(villager)) {
				ServerPlayer leader = leaderOf(villager);
				CompanionData.of(level).remove(NamedCreatures.figureId(villager));
				villager.removeAttached(BOND);
				if (leader != null) {
					leader.sendSystemMessage(Component.literal(villager.getName().getString() + ", your companion, has died."));
				}
			}
		});
		// Only while sneaking, or a player with a sword in hand would give it away each time they want to talk.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer leader && player.isShiftKeyDown()
				&& entity instanceof Villager villager && isCompanionOf(villager, leader)
				&& receive(villager, leader, leader.getMainHandItem()) ? InteractionResult.SUCCESS : InteractionResult.PASS);
	}

	/** True if this historical figure travels with a player, loaded or not. */
	public static boolean isCompanion(ServerLevel level, int figureId) {
		return CompanionData.of(level).has(figureId);
	}

	/**
	 * One of a player's companions.
	 *
	 * @param body     null while it is not loaded
	 * @param lastSeen where it is, or was when it was last loaded. Null if that is not known.
	 */
	public record Member(int figureId, Villager body, BlockPos lastSeen) {
	}

	/** Everyone who travels with this player in this level, loaded or not. */
	public static List<Member> partyOf(ServerPlayer player) {
		CompanionData data = CompanionData.of(player.level());
		List<Integer> figures = data.partyOf(player.getUUID());
		if (figures.isEmpty()) {
			return List.of();
		}
		Map<Integer, Villager> bodies = new HashMap<>();
		player.level().getEntities(EntityTypes.VILLAGER, villager -> villager.isAlive() && isCompanionOf(villager, player))
			.forEach(villager -> bodies.put(NamedCreatures.figureId(villager), villager));
		return figures.stream().map(id -> {
			Villager body = bodies.get(id);
			return new Member(id, body, body == null ? data.lastSeen(id) : body.blockPosition());
		}).toList();
	}

	private static void see(Villager villager) {
		if (villager.level() instanceof ServerLevel level) {
			CompanionData.of(level).see(NamedCreatures.figureId(villager), villager.blockPosition());
		}
	}

	/** True if the villager was handed what it has there, and will give it back. */
	public static boolean isLent(Villager villager, EquipmentSlot slot) {
		return villager.getDropChances().isPreserved(slot);
	}

	public static boolean isTravelling(LivingEntity entity) {
		return entity.hasAttached(BOND);
	}

	/** True for companions, and for the guards of a fortress. */
	private static boolean isFighter(LivingEntity entity) {
		return isTravelling(entity) || Guards.isGuard(entity);
	}

	public static boolean isCompanionOf(LivingEntity entity, ServerPlayer player) {
		Bond bond = entity.getAttached(BOND);
		return bond != null && bond.leader().equals(player.getUUID());
	}

	/** Whom a companion never hurts, not even with a stray arrow. */
	static boolean isFriend(Villager companion, LivingEntity other) {
		if (other instanceof Player || isTravelling(other)) {
			return true;
		}
		return other != companion.getTarget() && !MobRoles.areEnemies(companion, other)
			&& (other instanceof AbstractVillager || other instanceof IronGolem || other instanceof TamableAnimal pet && pet.isTame());
	}

	/** True if the companion was told to stay where it is. */
	public static boolean isWaiting(LivingEntity entity) {
		Bond bond = entity.getAttached(BOND);
		return bond != null && bond.waiting();
	}

	/**
	 * Asks a named villager to come along, and starts the journey if they agree.
	 *
	 * @param leadsPeople true for a ruler or other office holder, who has to stay
	 */
	public static Fellowship.Answer ask(ServerPlayer player, Villager villager, HistoricalFigure figure, boolean leadsPeople) {
		ServerLevel level = player.level();
		boolean friend = Society.regardOf(player, figure.id()).rank().compareTo(Regard.Rank.FRIEND) >= 0;
		// A friend comes along whatever their people think.
		int standing = Math.max(Standing.of(player, MobRoles.civilizationOf(villager)), friend ? Fellowship.TRUSTED : -100);
		Fellowship.Answer answer = Fellowship.ask(standing,
			CompanionData.of(level).partySize(player.getUUID()), !villager.isBaby(), leadsPeople);
		if (answer != Fellowship.Answer.JOINS || isTravelling(villager)) {
			return answer;
		}
		BlockPos home = villager.getAttachedOrElse(GOING_HOME, villager.blockPosition());
		villager.removeAttached(GOING_HOME);
		villager.setAttached(BOND, new Bond(player.getUUID(), false, home));
		CompanionData.of(level).add(figure.id(), player.getUUID());
		if (!villager.hasAttached(CreatureData.SKILLS)) {
			villager.setAttached(CreatureData.SKILLS, SkillSheet.of(figure));
		}
		if (villager.isSleeping()) {
			villager.stopSleeping();
		}
		villager.getNavigation().stop();
		// Villagers sometimes hold up something they sell, so this may replace it.
		arm(villager, figure.race());
		addGoals(villager);
		return answer;
	}

	public static void setWaiting(Villager villager, boolean waiting) {
		Bond bond = villager.getAttached(BOND);
		if (bond != null) {
			villager.setAttached(BOND, new Bond(bond.leader(), waiting, bond.home()));
			villager.getNavigation().stop();
			see(villager);
		}
	}

	/** Ends the journey. The companion hands back what it was given, and goes home once nobody is looking. */
	public static void part(Villager villager) {
		Bond bond = villager.getAttached(BOND);
		if (bond == null || !(villager.level() instanceof ServerLevel level)) {
			return;
		}
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			ItemStack held = villager.getItemBySlot(slot);
			if (!held.isEmpty()) {
				if (isLent(villager, slot)) {
					villager.spawnAtLocation(level, held.copy());
				}
				villager.setItemSlot(slot, ItemStack.EMPTY);
				villager.setDropChance(slot, 0);
			}
		}
		villager.setTarget(null);
		villager.setAggressive(false);
		villager.getNavigation().stop();
		villager.removeAttached(BOND);
		CompanionData.of(level).remove(NamedCreatures.figureId(villager));
		villager.setAttached(GOING_HOME, bond.home());
		updateWeaponBonus(villager);
	}

	/** All of a player's companions go home, whoever is not loaded as soon as they are. */
	public static void partAll(ServerPlayer player) {
		for (Member member : partyOf(player)) {
			if (member.body() != null) {
				part(member.body());
			} else {
				CompanionData.of(player.level()).remove(member.figureId());
			}
		}
	}

	public static SkillSheet skillsOf(Villager villager) {
		return villager.getAttachedOrElse(CreatureData.SKILLS, SkillSheet.EMPTY);
	}

	/** The leader if they are in the same level and alive, else null. */
	public static ServerPlayer leaderOf(LivingEntity companion) {
		Bond bond = companion.getAttached(BOND);
		return bond != null && companion.level() instanceof ServerLevel level
			&& level.getPlayerByUUID(bond.leader()) instanceof ServerPlayer leader && leader.isAlive() ? leader : null;
	}

	/** Takes a weapon, a piece of armor or a meal from the leader's hand. Returns false if the item is none of these. */
	private static boolean receive(Villager villager, ServerPlayer leader, ItemStack offered) {
		FoodProperties food = offered.get(DataComponents.FOOD);
		if (food != null) {
			if (villager.getHealth() >= villager.getMaxHealth()) {
				return false;
			}
			villager.heal(food.nutrition());
			offered.consume(1, leader);
			return true;
		}
		Equippable wearable = offered.get(DataComponents.EQUIPPABLE);
		EquipmentSlot slot;
		if (PlayerSkills.weaponSkill(offered) != null || ShootGoal.isBow(offered)) {
			slot = EquipmentSlot.MAINHAND;
		} else if (wearable != null && wearable.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
			slot = wearable.slot();
		} else {
			return false;
		}
		ItemStack old = villager.getItemBySlot(slot).copy();
		boolean borrowed = isLent(villager, slot);
		villager.setItemSlot(slot, offered.split(1));
		villager.setGuaranteedDrop(slot);
		if (borrowed && !old.isEmpty() && !leader.addItem(old)) {
			villager.spawnAtLocation((ServerLevel) villager.level(), old);
		}
		updateWeaponBonus(villager);
		leader.sendOverlayMessage(Component.literal(villager.getName().getString() + " takes the " + villager.getItemBySlot(slot).getHoverName().getString() + "."));
		return true;
	}

	/** Everyone brings a weapon of their own, of the kind they know best. It is never dropped. */
	private static void arm(Villager villager, String race) {
		SkillSheet skills = skillsOf(villager);
		Item weapon = Items.IRON_SWORD;
		int best = skills.level(Skill.SWORDSMAN);
		if (skills.level(Skill.AXEMAN) > best) {
			weapon = Items.IRON_AXE;
			best = skills.level(Skill.AXEMAN);
		}
		if (skills.level(Skill.SPEARMAN) > best) {
			weapon = Items.IRON_SPEAR;
			best = skills.level(Skill.SPEARMAN);
		}
		if (skills.level(Skill.MACEMAN) > best) {
			weapon = Items.MACE;
			best = skills.level(Skill.MACEMAN);
		}
		if (skills.level(Skill.ARCHER) > best) {
			// Dwarves make crossbows, the others bows.
			weapon = race.equalsIgnoreCase("DWARF") ? Items.CROSSBOW : Items.BOW;
		}
		villager.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon));
		villager.setDropChance(EquipmentSlot.MAINHAND, 0);
		updateWeaponBonus(villager);
	}

	private static void learn(Villager fighter, boolean shot) {
		Skill weapon = shot ? Skill.ARCHER : PlayerSkills.weaponSkill(fighter.getMainHandItem());
		SkillSheet before = skillsOf(fighter);
		SkillSheet after = shot ? before : before.practice(Skill.FIGHTER, PlayerSkills.REAL_FIGHT);
		if (weapon != null) {
			after = after.practice(weapon, PlayerSkills.REAL_FIGHT);
		}
		fighter.setAttached(CreatureData.SKILLS, after);
		ServerPlayer leader = leaderOf(fighter);
		if (weapon != null && after.level(weapon) > before.level(weapon)) {
			updateWeaponBonus(fighter);
			if (leader != null) {
				leader.sendSystemMessage(Component.literal(fighter.getName().getString() + " is now "
					+ weapon.title() + ": " + SkillLevels.nameOf(after.level(weapon))));
			}
		}
	}

	static void updateWeaponBonus(Villager villager) {
		Skill weapon = isFighter(villager) ? PlayerSkills.weaponSkill(villager.getMainHandItem()) : null;
		PlayerSkills.setBonus(villager, Attributes.ATTACK_DAMAGE, PlayerSkills.WEAPON_BONUS,
			weapon == null ? 0 : skillsOf(villager).bonus(weapon), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static void addGoals(Villager villager) {
		GoalSelector goals = ((MobAccessor) villager).dfworlds$goals();
		if (goals.getAvailableGoals().stream().anyMatch(wrapped -> wrapped.getGoal() instanceof CompanionGoals.Travel)) {
			return;
		}
		CompanionGoals.addTo(villager, goals, ((MobAccessor) villager).dfworlds$targets());
	}
}
