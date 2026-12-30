package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** The helm that makes a ship out of blocks, the ballista and what it shoots, and the goods that merchants send by sea. */
public final class ShipBlocks {
	public static final Block HELM = block("ship_helm", HelmBlock::new);
	public static final Block BALLISTA = block("ballista", BallistaBlock::new);
	public static final Item BOLT = item("ballista_bolt", new Item.Properties());
	public static final Item FREIGHT = item("freight", new Item.Properties().stacksTo(16));

	private ShipBlocks() {}

	private static Identifier id(String name) { return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, name); }

	private static Item item(String name, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(properties.setId(key)));
	}

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory) {
		Block block = Blocks.register(ResourceKey.create(Registries.BLOCK, id(name)), factory, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion().forceSolidOn());
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		BlockItem item = new BlockItem(block, new Item.Properties().useBlockDescriptionPrefix().setId(key));
		item.registerBlocks(Item.BY_BLOCK, item);
		Registry.register(BuiltInRegistries.ITEM, key, item);
		return block;
	}

	/** Has to come before anything asks for a block of a building. */
	public static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> {
			tab.accept(HELM);
			tab.accept(BALLISTA);
			tab.accept(BOLT);
		});
	}
}
