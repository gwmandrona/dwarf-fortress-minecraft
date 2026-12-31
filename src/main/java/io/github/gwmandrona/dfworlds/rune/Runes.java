package io.github.gwmandrona.dfworlds.rune;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.item.v1.ItemComponentTooltipProviderRegistry;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** Runes: signs of old peoples that do something if they are put together in the right way. Pictures, names and recipes come from tools/make_runes.py. */
public final class Runes {
	private static final Map<String, Script> SCRIPTS = new HashMap<>();

	public static final Block STONE = Blocks.register(ResourceKey.create(Registries.BLOCK, id("runestone")), RunestoneBlock::new,
		BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).strength(4, 30).requiresCorrectToolForDrops().noOcclusion().lightLevel(state -> 4));
	static final BlockEntityType<RunestoneBlockEntity> STONE_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("runestone"), FabricBlockEntityTypeBuilder.create(RunestoneBlockEntity::new, STONE).build());
	public static final Item STONE_ITEM = register("runestone", p -> new BlockItem(STONE, p), new Item.Properties().useBlockDescriptionPrefix());
	public static final Item CHISEL = register("rune_chisel", ChiselItem::new, new Item.Properties().durability(120));
	public static final Item RUBBING = register("rune_rubbing", RubbingItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

	private Runes() {}

	public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path); }

	private static Item register(String name, Function<Item.Properties, Item> maker, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, maker.apply(properties.setId(key)));
	}

	/** Has to come before anything asks for an item of the mod. */
	public static void initItems() {
		((BlockItem) STONE_ITEM).registerBlocks(Item.BY_BLOCK, STONE_ITEM);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("runes"), Carving.TYPE);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("rubbing"), RubbingItem.TYPE);
		ItemComponentTooltipProviderRegistry.addFirst(Carving.TYPE);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> tab.accept(CHISEL));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(tab -> tab.accept(STONE_ITEM));
	}

	public static void init() {
		RunePayloads.init();
		Runebook.init();
		Bearers.init();
		RuneCommands.init();
	}

	/** The runes of this world. Every dimension has the same. */
	public static synchronized Script script(ServerLevel level) { return SCRIPTS.computeIfAbsent(Alchemy.worldName(level), Script::new); }

	/** Whether runes can be carved into this. */
	public static boolean fits(ItemStack stack) {
		if (stack.isEmpty() || stack.getMaxStackSize() != 1 || !stack.isDamageableItem() || stack.is(CHISEL)) return false;
		return stack.has(DataComponents.WEAPON) || stack.has(DataComponents.BLOCKS_ATTACKS) || stack.is(Items.BOW) || stack.is(Items.CROSSBOW) || stack.has(DataComponents.EQUIPPABLE) && stack.get(DataComponents.EQUIPPABLE).slot().isArmor();
	}

	private static boolean isWorn(ItemStack stack) { return stack.has(DataComponents.EQUIPPABLE) && stack.get(DataComponents.EQUIPPABLE).slot() != EquipmentSlot.MAINHAND; }

	/** Gives a weapon or a piece of armor runes that somebody carved long ago. Nothing happens to anything else. */
	public static ItemStack inscribe(ServerLevel level, ItemStack stack, Random random) {
		if (fits(stack) && Carving.of(stack) == null) stack.set(Carving.TYPE, new Carving(Inscriptions.forGear(script(level), !isWorn(stack), random.nextInt(3) > 0, random), 1 + random.nextInt(3) * 0.1, 1));
		return stack;
	}

	/** What runes add to the worth of a thing, in copper. */
	public static double worth(ItemStack stack) { return Carving.of(stack) == null ? 0 : 10 * Carving.of(stack).signs().size() * Carving.of(stack).force(); }
}
