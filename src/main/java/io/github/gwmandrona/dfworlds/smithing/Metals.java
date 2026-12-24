package io.github.gwmandrona.dfworlds.smithing;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorMaterials;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * The mod's own blocks and items: tin, bronze, steel and adamantine, and what is made of them. Their pictures, recipes and
 * names come from tools/make_metals.py.
 */
public final class Metals {
	private static final Map<String, Item> ITEMS = new LinkedHashMap<>();

	public static final Block TIN_ORE = block("tin_ore", BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_ORE), false);
	public static final Block DEEPSLATE_TIN_ORE = block("deepslate_tin_ore", BlockBehaviour.Properties.ofFullCopy(Blocks.DEEPSLATE_IRON_ORE), false);
	/** Hard to dig, but not as slow as the obsidian around it. */
	public static final Block ADAMANTINE_ORE = ore("adamantine_ore", BlockBehaviour.Properties.ofFullCopy(Blocks.ANCIENT_DEBRIS));
	public static final Block BRONZE_BLOCK = block("bronze_block", BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK), false);
	public static final Block STEEL_BLOCK = block("steel_block", BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK), false);
	public static final Block ADAMANTINE_BLOCK = block("adamantine_block", BlockBehaviour.Properties.ofFullCopy(Blocks.NETHERITE_BLOCK), true);

	static {
		for (String name : List.of("raw_tin", "tin_ingot", "bronze_ingot", "pig_iron", "steel_ingot")) {
			item(name, new Item.Properties());
		}
		// No fire that people can make harms it.
		for (String name : List.of("raw_adamantine", "adamantine_strand", "adamantine_wafer")) {
			item(name, new Item.Properties().fireResistant());
		}
		// As sharp as iron, and it lasts longer. Digs what iron digs.
		gear("bronze", new ToolMaterial(BlockTags.INCORRECT_FOR_IRON_TOOL, 375, 5.5F, 2, 16, materials("bronze")), 18, 2, 5, 6, 2, 0, SoundEvents.ARMOR_EQUIP_GOLD, 6, -3.1F, p -> p);
		// Between iron and diamond, but it digs what diamond digs: obsidian, and adamantine.
		gear("steel", new ToolMaterial(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 900, 7, 2.5F, 12, materials("steel")), 26, 2, 6, 7, 3, 1, SoundEvents.ARMOR_EQUIP_IRON, 5.5F, -3, p -> p);
		// Better than netherite in every way but one: it weighs nothing, so it does not help anyone to stand firm.
		gear("adamantine", new ToolMaterial(BlockTags.INCORRECT_FOR_NETHERITE_TOOL, 2600, 11, 5, 20, materials("adamantine")), 44, 3, 6, 8, 3, 4, SoundEvents.ARMOR_EQUIP_CHAIN, 5, -2.8F,
			Item.Properties::fireResistant);
	}

	private Metals() {
	}

	private static TagKey<Item> materials(String metal) {
		return TagKey.create(Registries.ITEM, id(metal + "_tool_materials"));
	}

	/** Everything that Minecraft makes of iron. The numbers for each tool are Minecraft's own, except for the axe, which differs with every metal there too. */
	private static void gear(String metal, ToolMaterial material, int armorDurability, int boots, int leggings, int chestplate, int helmet, float toughness,
			Holder<SoundEvent> sound, float axeDamage, float axeSpeed, UnaryOperator<Item.Properties> more) {
		item(metal + "_sword", more.apply(new Item.Properties().sword(material, 3, -2.4F)));
		item(metal + "_spear", more.apply(new Item.Properties().spear(material, 1, 1, 0.55F, 2.5F, 10, 6.75F, 5.1F, 11.25F, 4.6F)));
		item(metal + "_shovel", more.apply(new Item.Properties().shovel(material, 1.5F, -3)));
		item(metal + "_pickaxe", more.apply(new Item.Properties().pickaxe(material, 1, -2.8F)));
		item(metal + "_axe", more.apply(new Item.Properties().axe(material, axeDamage, axeSpeed)));
		item(metal + "_hoe", more.apply(new Item.Properties().hoe(material, -material.attackDamageBonus(), 0)));
		ArmorMaterial armor = new ArmorMaterial(armorDurability, ArmorMaterials.makeDefense(boots, leggings, chestplate, helmet, chestplate), material.enchantmentValue(), sound, toughness, 0,
			materials(metal), ResourceKey.create(EquipmentAssets.ROOT_ID, id(metal)));
		for (ArmorType type : List.of(ArmorType.HELMET, ArmorType.CHESTPLATE, ArmorType.LEGGINGS, ArmorType.BOOTS)) {
			item(metal + "_" + type.getName(), more.apply(new Item.Properties().humanoidArmor(armor, type)));
		}
	}

	static void init() {
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("workmanship"), Workmanship.TYPE);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(tab ->
			named("raw_", "_ingot", "pig_", "_strand", "_wafer").forEach(tab::accept));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(tab -> named("_ore").forEach(tab::accept));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.BUILDING_BLOCKS).register(tab -> named("_block").forEach(tab::accept));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> named("_shovel", "_pickaxe", "_axe", "_hoe").forEach(tab::accept));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(tab ->
			named("_sword", "_spear", "_axe", "_helmet", "_chestplate", "_leggings", "_boots").forEach(tab::accept));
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
