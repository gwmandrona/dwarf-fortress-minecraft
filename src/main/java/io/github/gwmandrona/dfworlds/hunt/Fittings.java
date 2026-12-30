package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What parts of beasts do on the gear that they are bound to. Each piece of gear has room for one. */
public final class Fittings {
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final int DARK = 7, POISONED = 100;

	private Fittings() {}

	public static boolean fits(Part part, ItemStack gear) {
		if (gear.isEmpty() || gear.getMaxStackSize() != 1) return false;
		boolean bow = gear.is(Items.BOW) || gear.is(Items.CROSSBOW);
		return switch (part.gear()) {
			case BOW -> bow;
			case WEAPON -> !bow && gear.has(DataComponents.WEAPON);
			case ARMOR -> gear.isDamageableItem() && gear.has(DataComponents.EQUIPPABLE) && java.util.List.of(ARMOR).contains(gear.get(DataComponents.EQUIPPABLE).slot());
			case NONE -> false;
		};
	}

	private static boolean has(ItemStack gear, Part part) { return gear.has(Fitting.TYPE) && gear.get(Fitting.TYPE).part() == part; }

	/** What all armor of somebody does together, as a share. */
	private static double worn(LivingEntity who, Part part) {
		double sum = 0;
		for (EquipmentSlot slot : ARMOR) if (has(who.getItemBySlot(slot), part)) sum += part.power();
		return sum;
	}

	/** How much of a blow somebody feels in their armor. */
	static double shelter(ServerPlayer player, DamageSource source) {
		if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return 1;
		double left = 1;
		if (source.is(DamageTypeTags.IS_FALL)) left *= 1 - worn(player, Part.GREAT_FEATHER);
		if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION)) left *= 1 - worn(player, Part.WYRM_SCALE);
		if (source.getDirectEntity() instanceof Projectile) left *= 1 - worn(player, Part.CHITIN);
		if (source.getEntity() instanceof LivingEntity attacker) {
			if (source.getDirectEntity() == attacker) left *= 1 - worn(player, Part.THICK_HIDE);
			if (attacker.is(EntityTypeTags.UNDEAD)) left *= 1 - worn(player, Part.GRAVE_WAX);
		}
		if (player.level().getMaxLocalRawBrightness(player.blockPosition()) <= DARK) left *= 1 - worn(player, Part.PALE_EYE);
		return left;
	}

	/** How much more a weapon does because of what is bound to it. */
	static double edge(ServerPlayer player, LivingEntity victim, ItemStack weapon, boolean arrow, boolean open) {
		if (!weapon.has(Fitting.TYPE)) return 1;
		Part part = weapon.get(Fitting.TYPE).part();
		boolean works = switch (part) {
			case SINEW -> arrow;
			case FANG -> victim.getHealth() < victim.getMaxHealth() / 2;
			case CLAW -> open;
			case HORN -> player.isSprinting();
			case GREAT_BONE -> victim.getBbHeight() * victim.getBbWidth() * victim.getBbWidth() > player.getBbHeight() * player.getBbWidth() * player.getBbWidth();
			default -> false;
		};
		return works ? 1 + part.power() : 1;
	}

	/** Once a blow has landed. */
	static void after(ServerPlayer player, LivingEntity victim, DamageSource source) {
		if (source.getDirectEntity() == player && has(player.getMainHandItem(), Part.VENOM_SAC) && player.getRandom().nextDouble() < Part.VENOM_SAC.power()) victim.addEffect(new MobEffectInstance(MobEffects.POISON, POISONED, 1), player);
	}

	/** The share of the usual distance from which others notice somebody. */
	public static double visibility(ServerPlayer player) { return 1 - worn(player, Part.SHADOW_WISP); }

	static void tick(ServerPlayer player) {
		// One heart is enough for anybody.
		boolean strong = CreatureModule.isDfLevel(player.level()) && worn(player, Part.GREAT_HEART) > 0;
		PlayerSkills.setBonus(player, Attributes.MAX_HEALTH, Hunt.id("great_heart"), strong ? Part.GREAT_HEART.power() : 0, AttributeModifier.Operation.ADD_VALUE);
		if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
	}
}
