package io.github.gwmandrona.dfworlds.creature;

import io.github.gwmandrona.dfworlds.creature.mixin.AbstractArrowAccessor;
import io.github.gwmandrona.dfworlds.smithing.Blows;
import io.github.gwmandrona.dfworlds.kitchen.Boons;
import io.github.gwmandrona.dfworlds.story.Property;
import java.util.Map;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Players get better at what they do. Untrained players fight exactly as in vanilla. */
public final class PlayerSkills {
	/** At this rate about 600 hits on real enemies make a Legendary fighter. */
	static final int REAL_FIGHT = 30;
	/** Hitting something that is no threat teaches little. */
	private static final int HARMLESS = 3;
	private static final int SNEAKING = 10;
	private static final int SNEAK_CHECK_TICKS = 40;
	private static final double SNEAK_RANGE = 16;

	static final Identifier WEAPON_BONUS = CreatureData.id("weapon_skill");
	private static final Identifier FIGHTER_BONUS = CreatureData.id("fighter_skill");
	private static final Identifier ARMOR_BONUS = CreatureData.id("armor_skill");

	/** Shows a player what they learned. */
	public interface Practiced {
		/** @return false if this player's game cannot show it */
		boolean show(ServerPlayer player, Skill skill, int before, int after);
	}

	public static final Event<Practiced> PRACTICED = EventFactory.createArrayBacked(Practiced.class, listeners -> (player, skill, before, after) -> {
		boolean shown = false;
		for (Practiced listener : listeners) {
			shown |= listener.show(player, skill, before, after);
		}
		return shown;
	});

	private PlayerSkills() {
	}

	static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((victim, source, dealt, taken, blocked) -> afterDamage(victim, source, taken, blocked));
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof AbstractArrow arrow) {
				boostArrow(arrow, level);
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> server.getPlayerList().getPlayers().forEach(PlayerSkills::tick));
	}

	public static SkillSheet of(ServerPlayer player) {
		return player.getAttachedOrElse(CreatureData.SKILLS, SkillSheet.EMPTY);
	}

	public static void practice(ServerPlayer player, Skill skill, int amount) {
		SkillSheet before = of(player);
		SkillSheet after = before.practice(skill, Boons.practice(player, Property.practice(player, amount)));
		player.setAttached(CreatureData.SKILLS, after);
		if (!PRACTICED.invoker().show(player, skill, before.experience(skill), after.experience(skill)) && after.level(skill) > before.level(skill)) {
			player.sendOverlayMessage(Component.literal(skill.title() + ": " + SkillLevels.nameOf(after.level(skill))));
		}
	}

	/** Gives a new character at least these skill levels, without a message. */
	public static void begin(ServerPlayer player, Map<Skill, Integer> levels) {
		SkillSheet skills = of(player);
		for (Map.Entry<Skill, Integer> entry : levels.entrySet()) {
			skills = skills.practice(entry.getKey(), SkillLevels.experienceFor(entry.getValue()) - skills.experience(entry.getKey()));
		}
		player.setAttached(CreatureData.SKILLS, skills);
	}

	/** A new character of the same player begins without any of this. */
	public static void forget(ServerPlayer player) {
		player.removeAttached(CreatureData.SKILLS);
	}

	/** Share of the normal distance at which others notice the player. */
	public static double visibility(ServerPlayer player) {
		return isActive(player) && player.isCrouching() ? 1 - of(player).bonus(Skill.AMBUSHER) : 1;
	}

	private static boolean isActive(ServerPlayer player) {
		return CreatureModule.isDfLevel(player.level());
	}

	private static void afterDamage(LivingEntity victim, DamageSource source, float taken, boolean blocked) {
		if (victim instanceof ServerPlayer player && isActive(player) && source.getEntity() instanceof LivingEntity attacker
				&& attacker != player) {
			if (blocked) {
				practice(player, Skill.SHIELD_USER, REAL_FIGHT);
			} else if (taken > 0 && player.getArmorValue() > 0) {
				practice(player, Skill.ARMOR_USER, REAL_FIGHT);
			}
		}
		if (source.getEntity() instanceof ServerPlayer player && player != victim && isActive(player) && taken > 0) {
			int amount = fightsBack(victim, player) ? REAL_FIGHT : HARMLESS;
			if (source.getDirectEntity() instanceof AbstractArrow) {
				practice(player, Skill.ARCHER, amount);
			} else if (source.getDirectEntity() == player) {
				practice(player, Skill.FIGHTER, amount);
				Skill weapon = weaponSkill(player.getMainHandItem());
				if (weapon != null) {
					practice(player, weapon, amount);
				}
			}
		}
	}

	private static boolean fightsBack(LivingEntity victim, ServerPlayer player) {
		return victim instanceof Enemy || victim instanceof ServerPlayer || victim instanceof Mob mob && mob.getTarget() == player;
	}

	static Skill weaponSkill(ItemStack held) {
		if (held.isEmpty()) {
			return Skill.STRIKER;
		}
		if (held.is(ItemTags.SWORDS) || Blows.isBlade(held)) {
			return Skill.SWORDSMAN;
		}
		if (held.is(ItemTags.AXES) || Blows.isHalberd(held)) {
			return Skill.AXEMAN;
		}
		if (held.is(ItemTags.SPEARS) || held.is(Items.TRIDENT)) {
			return Skill.SPEARMAN;
		}
		return held.is(Items.MACE) || Blows.isBlunt(held) ? Skill.MACEMAN : null;
	}

	private static void boostArrow(AbstractArrow arrow, ServerLevel level) {
		SkillSheet skills = arrow.getOwner() instanceof ServerPlayer player ? of(player)
			: arrow.getOwner() instanceof Villager companion && Companions.isTravelling(companion) ? Companions.skillsOf(companion) : null;
		if (skills != null && CreatureModule.isDfLevel(level)
				&& !arrow.hasAttached(CreatureData.ARROW_BOOSTED)) {
			arrow.setAttached(CreatureData.ARROW_BOOSTED, true);
			arrow.setBaseDamage(((AbstractArrowAccessor) arrow).dfworlds$baseDamage() * (1 + skills.bonus(Skill.ARCHER)));
		}
	}

	private static void tick(ServerPlayer player) {
		boolean active = isActive(player);
		SkillSheet skills = active ? of(player) : SkillSheet.EMPTY;
		Skill weapon = weaponSkill(player.getMainHandItem());
		setBonus(player, Attributes.ATTACK_DAMAGE, WEAPON_BONUS, weapon == null ? 0 : skills.bonus(weapon),
			AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		setBonus(player, Attributes.ATTACK_SPEED, FIGHTER_BONUS, skills.bonus(Skill.FIGHTER),
			AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		setBonus(player, Attributes.KNOCKBACK_RESISTANCE, ARMOR_BONUS,
			player.getArmorValue() > 0 ? skills.bonus(Skill.ARMOR_USER) : 0, AttributeModifier.Operation.ADD_VALUE);
		if (!active) {
			return;
		}
		recoverShield(player, skills.bonus(Skill.SHIELD_USER));
		if (player.tickCount % SNEAK_CHECK_TICKS == 0 && isSneakingUnnoticed(player)) {
			practice(player, Skill.AMBUSHER, SNEAKING);
		}
	}

	/** Adds, changes or, at 0, removes a modifier that lasts until the entity unloads. */
	public static void setBonus(LivingEntity fighter, Holder<Attribute> attribute, Identifier id, double amount,
			AttributeModifier.Operation operation) {
		AttributeInstance instance = fighter.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		AttributeModifier current = instance.getModifier(id);
		if (amount == 0) {
			if (current != null) {
				instance.removeModifier(id);
			}
		} else if (current == null || current.amount() != amount) {
			instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, operation));
		}
	}

	/** Ends a disabled shield's cooldown early: with a bonus of 0.5, when half of it is left. */
	private static void recoverShield(ServerPlayer player, double bonus) {
		if (bonus <= 0) {
			return;
		}
		ItemCooldowns cooldowns = player.getCooldowns();
		for (ItemStack held : new ItemStack[] {player.getMainHandItem(), player.getOffhandItem()}) {
			if (held.is(Items.SHIELD) && cooldowns.isOnCooldown(held) && cooldowns.getCooldownPercent(held, 0) <= bonus) {
				cooldowns.removeCooldown(cooldowns.getCooldownGroup(held));
			}
		}
	}

	private static boolean isSneakingUnnoticed(ServerPlayer player) {
		if (!player.isCrouching() || player.isCreative() || player.isSpectator()) {
			return false;
		}
		boolean unnoticed = false;
		for (Mob mob : player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(SNEAK_RANGE),
				mob -> mob instanceof Enemy && mob.isAlive())) {
			if (mob.getTarget() == player) {
				return false;
			}
			unnoticed |= mob.hasLineOfSight(player);
		}
		return unnoticed;
	}
}
