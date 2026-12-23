package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.living.Form;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/** What a thing made in a strange mood can do. None of them ever wears out. */
final class Masterwork {
	private static final int LINE = 32;

	private Masterwork() {}

	static ItemStack create(RegistryAccess registries, Form form, String material) {
		// Small things all are the same item, which nothing in the game uses up.
		ItemStack stack = form.isCharm() ? new ItemStack(Items.HEART_OF_THE_SEA)
			: new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(form.itemOf(material))));
		stack.set(DataComponents.RARITY, Rarity.EPIC);
		if (stack.isDamageableItem()) stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
		ItemEnchantments.Mutable enchantments = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
		switch (form) {
			case SWORD -> enchant(enchantments, registries, Enchantments.SHARPNESS, 5, Enchantments.LOOTING, 3);
			case AXE -> enchant(enchantments, registries, Enchantments.SHARPNESS, 5, Enchantments.EFFICIENCY, 5);
			case HAMMER -> enchant(enchantments, registries, Enchantments.DENSITY, 5, Enchantments.KNOCKBACK, 2);
			case PICK -> enchant(enchantments, registries, Enchantments.EFFICIENCY, 5, Enchantments.FORTUNE, 3);
			case BOW -> enchant(enchantments, registries, Enchantments.POWER, 5, Enchantments.PUNCH, 2);
			case CROSSBOW -> enchant(enchantments, registries, Enchantments.QUICK_CHARGE, 3, Enchantments.PIERCING, 4);
			case HELM, HOOD, CROWN -> enchant(enchantments, registries, Enchantments.PROTECTION, 4, Enchantments.RESPIRATION, 3);
			case BREASTPLATE, JERKIN, ROBE -> enchant(enchantments, registries, Enchantments.PROTECTION, 4, Enchantments.THORNS, 3);
			case BOOTS -> enchant(enchantments, registries, Enchantments.PROTECTION, 4, Enchantments.FEATHER_FALLING, 4);
			case SHIELD -> bless(stack, Attributes.KNOCKBACK_RESISTANCE, 0.5, AttributeModifier.Operation.ADD_VALUE);
			case RING -> charm(stack, "gold_nugget", Attributes.ATTACK_DAMAGE, 2, AttributeModifier.Operation.ADD_VALUE);
			case AMULET -> charm(stack, "heart_of_the_sea", Attributes.MAX_HEALTH, 6, AttributeModifier.Operation.ADD_VALUE);
			case FIGURINE -> charm(stack, "armor_stand", Attributes.ARMOR, 4, AttributeModifier.Operation.ADD_VALUE);
			case GOBLET -> charm(stack, "flower_pot", Attributes.MOVEMENT_SPEED, 0.12, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
			case SCEPTER -> charm(stack, "blaze_rod", Attributes.ENTITY_INTERACTION_RANGE, 1, AttributeModifier.Operation.ADD_VALUE);
		}
		if (!enchantments.keySet().isEmpty()) stack.set(DataComponents.ENCHANTMENTS, enchantments.toImmutable());
		return stack;
	}

	private static void enchant(ItemEnchantments.Mutable on, RegistryAccess registries, ResourceKey<Enchantment> first, int firstLevel,
			ResourceKey<Enchantment> second, int secondLevel) {
		var known = registries.lookupOrThrow(Registries.ENCHANTMENT);
		on.set(known.getOrThrow(first), firstLevel);
		on.set(known.getOrThrow(second), secondLevel);
	}

	/** Something to hold in the other hand. */
	private static void charm(ItemStack stack, String look, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
		stack.set(DataComponents.ITEM_MODEL, Identifier.withDefaultNamespace(look));
		stack.set(DataComponents.MAX_STACK_SIZE, 1);
		bless(stack, attribute, amount, operation);
	}

	private static void bless(ItemStack stack, Holder<Attribute> attribute, double amount, AttributeModifier.Operation operation) {
		stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.builder().add(attribute,
			new AttributeModifier(Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, "masterwork"), amount, operation), EquipmentSlotGroup.OFFHAND).build());
	}

	/** Breaks a description into lines that fit on the screen. */
	static List<String> lines(String text) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.split(" ")) {
			if (!line.isEmpty() && line.length() + word.length() >= LINE) {
				lines.add(line.toString());
				line.setLength(0);
			}
			line.append(line.isEmpty() ? "" : " ").append(word);
		}
		if (!line.isEmpty()) lines.add(line.toString());
		return lines;
	}
}
