package io.github.gwmandrona.dfworlds.smithing;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.AttackRange;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Weapon;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/**
 * The mod's own metals, and what is made of them. Their pictures, recipes and names come from tools/make_metals.py.
 */
public final class Metals {
	private static final Map<String, Item> ITEMS = new LinkedHashMap<>();
	/** Half of what comes from the front is turned away. A shield turns away all of it. */
	private static Item.Properties parrying(Item.Properties properties) {
		return properties.delayedComponent(DataComponents.BLOCKS_ATTACKS, context -> new BlocksAttacks(0.15F, 1, List.of(new BlocksAttacks.DamageReduction(70, Optional.empty(), 0, 0.5F)),
			new BlocksAttacks.ItemDamageFunction(3, 1, 0.5F), Optional.of(context.getOrThrow(DamageTypeTags.BYPASSES_SHIELD)), Optional.of(SoundEvents.SHIELD_BLOCK), Optional.of(SoundEvents.SHIELD_BREAK)));
	}

	public static final Block TIN_ORE = block("tin_ore", BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_ORE), false);
	public static final Block DEEPSLATE_TIN_ORE = block("deepslate_tin_ore", BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_IRON_ORE), false);
	/** Hard to dig, but not as slow as the obsidian around it. */
	public static final Block ADAMANTINE_ORE = ore("adamantine_ore", BlockBehaviour.Properties.ofFullCopy(Blocks.ANCIENT_DEBRIS));
	public static final Block BRONZE_BLOCK = block("bronze_block", BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK), false);
	public static final Block STEEL_BLOCK = block("steel_block", BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK), false);
	public static final Block ADAMANTINE_BLOCK = block("adamantine_block", BlockBehaviour.Properties.ofFullCopy(Blocks.NETHERITE_BLOCK), true);
	public static final Block SILVER_BLOCK = block("silver_block", BlockBehaviour.Properties.ofFullCopy(Blocks.GOLD_BLOCK), false);
	public static final Block PLATINUM_BLOCK = block("platinum_block", BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK), false);
	/** In stone and in deepslate. */
	public static final List<Block> LATE_ORES;
	/** Where alloys are melted. */
	public static final Block CRUCIBLE = withItem("crucible", Blocks.register(blockKey("crucible"), CrucibleBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN)
		.strength(2, 6).sound(BlockSoundSets.DECORATED_POT).noOcclusion().lightLevel(state -> state.getValue(CrucibleBlock.CONTENTS) == CrucibleBlock.Contents.MOLTEN ? 12 : 0)), false);
	static final BlockEntityType<CrucibleBlockEntity> CRUCIBLE_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("crucible"),
		FabricBlockEntityTypeBuilder.create(CrucibleBlockEntity::new, CRUCIBLE).build());

	static {
		List<Block> late = new ArrayList<>();
		for (String metal : List.of("zinc", "nickel", "bismuth", "silver", "lead", "platinum")) {
			boolean isHard = metal.equals("platinum");
			late.add(block(metal + "_ore", BlockBehaviour.Properties.ofFullCopy(isHard ? Blocks.DIAMOND_ORE : Blocks.IRON_ORE), false));
			late.add(block("deepslate_" + metal + "_ore", BlockBehaviour.Properties.ofFullCopy(isHard ? Blocks.DEEPSLATE_DIAMOND_ORE : Blocks.DEEPSLATE_IRON_ORE), false));
			item("raw_" + metal, new Item.Properties());
			item(metal + "_ingot", new Item.Properties());
		}
		LATE_ORES = List.copyOf(late);
		for (String name : List.of("raw_tin", "tin_ingot", "bronze_ingot", "pig_iron", "steel_ingot")) {
			item(name, new Item.Properties());
		}
		// No fire that people can make harms it.
		for (String name : List.of("raw_adamantine", "adamantine_strand", "adamantine_wafer")) {
			item(name, new Item.Properties().fireResistant());
		}
		// As sharp as iron, and it lasts longer. Digs what iron digs.
		gear("bronze", new ToolMaterial(BlockTags.INCORRECT_FOR_IRON_TOOL, 375, 5.5F, 2, 16, materials("bronze")), 18, 2, 5, 6, 2, 0, 0, SoundEvents.ARMOR_EQUIP_GOLD, 6, -3.1F, p -> p);
		// Between iron and diamond, but it digs what diamond digs: obsidian, and adamantine.
		gear("steel", new ToolMaterial(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 900, 7, 2.5F, 12, materials("steel")), 26, 2, 6, 7, 3, 1, 0, SoundEvents.ARMOR_EQUIP_IRON, 5.5F, -3, p -> p);
		// Better than netherite in every way but one: it weighs nothing, so it does not help anyone to stand firm.
		gear("adamantine", new ToolMaterial(BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 2600, 11, 5, 20, materials("adamantine")), 44, 3, 6, 8, 3, 4, 0, SoundEvents.ARMOR_EQUIP_CHAIN, 5, -2.8F,
			p -> p.fireResistant().component(Traits.TYPE, Traits.inherent(Trait.KEEN, 1)));
		// Soft, and soon worn out. But it takes to spells like gold, and the dead cannot bear it.
		gear("silver", new ToolMaterial(BlockTags.INCORRECT_FOR_IRON_TOOL, 200, 7, 1.5F, 22, materials("silver")), 12, 2, 4, 5, 2, 0, 0, SoundEvents.ARMOR_EQUIP_GOLD, 6, -3,
			p -> p.component(Traits.TYPE, Traits.inherent(Trait.HALLOWED, 2)));
		// As rare as diamond and as heavy as metal gets. Unlike diamond, it takes other metals in.
		gear("platinum", new ToolMaterial(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 1100, 6, 2.5F, 9, materials("platinum")), 30, 3, 6, 8, 3, 2, 0.05F, SoundEvents.ARMOR_EQUIP_IRON, 5.5F, -3.1F,
			p -> p.component(Traits.TYPE, Traits.inherent(Trait.HEAVY, 2)));
		weapons("iron", ToolMaterial.IRON, p -> p);
	}

	private Metals() {
	}

	private static TagKey<Item> materials(String metal) {
		return TagKey.create(Registries.ITEM, id(metal + "_tool_materials"));
	}

	/** Everything that Minecraft makes of iron. The numbers for each tool are Minecraft's own, except for the axe, which differs with every metal there too. */
	private static void gear(String metal, ToolMaterial material, int armorDurability, int boots, int leggings, int chestplate, int helmet, float toughness,
			float firmness, Holder<SoundEvent> sound, float axeDamage, float axeSpeed, UnaryOperator<Item.Properties> more) {
		item(metal + "_sword", more.apply(new Item.Properties().sword(material, 3, -2.4F)));
		item(metal + "_spear", more.apply(new Item.Properties().spear(material, 1, 1, 0.55F, 2.5F, 10, 6.75F, 5.1F, 11.25F, 4.6F)));
		item(metal + "_shovel", more.apply(new Item.Properties().shovel(material, 1.5F, -3)));
		item(metal + "_pickaxe", more.apply(new Item.Properties().pickaxe(material, 1, -2.8F)));
		item(metal + "_axe", more.apply(new Item.Properties().axe(material, axeDamage, axeSpeed)));
		weapons(metal, material, more);
		item(metal + "_hoe", more.apply(new Item.Properties().hoe(material, -material.attackDamageBonus(), 0)));
		ArmorMaterial armor = new ArmorMaterial(armorDurability, ArmorMaterials.makeDefense(boots, leggings, chestplate, helmet, chestplate), material.enchantmentValue(), sound, toughness, firmness,
			materials(metal), ResourceKey.create(EquipmentAssets.ROOT_ID, id(metal)));
		for (ArmorType type : List.of(ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS)) {
			item(metal + "_" + type.getName(), more.apply(new Item.Properties().humanoidArmor(armor, type)));
		}
	}

	/** What the mod makes of every hard metal, and Minecraft does not. How each strikes is in {@link Blows}. */
	private static void weapons(String metal, ToolMaterial material, UnaryOperator<Item.Properties> more) {
		item(metal + "_dagger", more.apply(weapon(material, 1, 2.2F, 0, 0).component(DataComponents.ATTACK_RANGE, range(0, 2.5F))));
		item(metal + "_greatsword", more.apply(parrying(weapon(material, 5, 1, 0.6, 0).component(DataComponents.ATTACK_RANGE, range(0, 3.5F)))));
		item(metal + "_war_hammer", more.apply(weapon(material, 7, 0.8F, 0, 4)));
		item(metal + "_halberd", more.apply(weapon(material, 5.5F, 0.9F, 0, 0).component(DataComponents.ATTACK_RANGE, range(1.5F, 4.5F))));
		item(metal + "_flail", more.apply(weapon(material, 4, 1.1F, 0, 0)));
	}

	private static AttackRange range(float least, float most) {
		return new AttackRange(least, most, least, most + 2, 0.3F, 1);
	}

	/**
	 * @param damage  before what the metal adds
	 * @param speed   blows in a second
	 * @param sweep   the share of the damage that everyone beside the enemy takes
	 * @param opening seconds without a shield for whoever stopped the blow with one
	 */
	private static Item.Properties weapon(ToolMaterial material, float damage, float speed, double sweep, float opening) {
		ItemAttributeModifiers.Builder adds = ItemAttributeModifiers.builder()
			.add(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID, damage + material.attackDamageBonus(), AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
			.add(Attributes.ATTACK_SPEED, new AttributeModifier(Item.BASE_ATTACK_SPEED_ID, speed - 4, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
		if (sweep > 0) {
			adds.add(Attributes.SWEEPING_DAMAGE_RATIO, new AttributeModifier(id("sweep"), sweep, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
		}
		return new Item.Properties().durability(material.durability()).repairable(material.repairItems()).enchantable(material.enchantmentValue()).attributes(adds.build())
			.component(DataComponents.WEAPON, new Weapon(1, opening));
	}

	static void init() {
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("workmanship"), Workmanship.TYPE);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("traits"), Traits.TYPE);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("alloy"), Cast.TYPE);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("past"), Chronicle.TYPE);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(tab ->
			named("raw_", "_ingot", "pig_", "_strand", "_wafer").forEach(tab::accept));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(tab -> named("_ore").forEach(tab::accept));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(tab -> named("_block").forEach(tab::accept));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(tab -> tab.accept(CRUCIBLE));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> named("_shovel", "_pickaxe", "_axe", "_hoe").forEach(tab::accept));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(tab ->
			named("_sword", "_spear", "_axe", "_dagger", "_greatsword", "_war_hammer", "_halberd", "_flail", "_helmet", "_chestplate", "_leggings", "_boots").forEach(tab::accept));
	}

	private static List<Item> named(String... parts) {
		List<Item> found = new ArrayList<>();
		ITEMS.forEach((name, item) -> {
			for (String part : parts) {
				if (name.contains(part)) {
					found.add(item);
					break;
				}
			}
		});
		return found;
	}

	/** Zinc, nickel, bismuth, silver, lead or platinum. */
	public static boolean isLateOre(Block block) {
		return LATE_ORES.contains(block);
	}

	/** One of the mod's own items, such as "steel_ingot". */
	public static Item item(String name) {
		Item item = ITEMS.get(name);
		if (item == null) {
			throw new IllegalArgumentException("No item " + name);
		}
		return item;
	}

	private static void item(String name, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		ITEMS.put(name, Registry.register(BuiltInRegistries.ITEM, key, new Item(properties.setId(key))));
	}

	private static Block ore(String name, BlockBehaviour.Properties properties) {
		return withItem(name, Blocks.register(blockKey(name), p -> new DropExperienceBlock(UniformInt.of(3, 7), p), properties), true);
	}

	private static Block block(String name, BlockBehaviour.Properties properties, boolean fireproof) {
		return withItem(name, Blocks.register(blockKey(name), properties), fireproof);
	}

	private static ResourceKey<Block> blockKey(String name) {
		return ResourceKey.create(Registries.BLOCK, id(name));
	}

	private static Block withItem(String name, Block block, boolean fireproof) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		Item.Properties properties = new Item.Properties().useBlockDescriptionPrefix().setId(key);
		BlockItem item = new BlockItem(block, fireproof ? properties.fireResistant() : properties);
		item.registerBlocks(Item.BY_BLOCK, item);
		ITEMS.put(name, Registry.register(BuiltInRegistries.ITEM, key, item));
		return block;
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}
}
