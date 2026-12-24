package io.github.gwmandrona.dfworlds.cavern;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.LinkedHashMap;
import java.util.Map;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The crops of the caverns: plump helmets and their kin. They grow wild on cavern soil, and spread slowly in the dark, so
 * a few of them make a field. Their pictures, recipes and names come from tools/make_plants.py.
 */
public final class CavernPlants {
	private static final TagKey<Block> SOIL = TagKey.create(Registries.BLOCK, id("cavern_soil"));
	private static final Map<String, Item> ITEMS = new LinkedHashMap<>();

	static {
		plant("plump_helmet", new Item.Properties().food(new FoodProperties.Builder().nutrition(4).saturationModifier(0.4F).build()));
		plant("cave_wheat", new Item.Properties());
		plant("sweet_pod", new Item.Properties().food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.2F).build()));
		plant("pig_tail", new Item.Properties());
		plant("dimple_cup", new Item.Properties());
		plant("quarry_bush", new Item.Properties().food(new FoodProperties.Builder().nutrition(3).saturationModifier(0.6F).build()));
	}

	/** Spreads like a mushroom: in the dark, and only until there are a few around. */
	private static final class Crop extends VegetationBlock {
		private static final VoxelShape SHAPE = Block.column(10, 0, 12);
		private static final int SPREAD_ODDS = 16;
		private static final int DIM = 12;
		private static final int CROWDED = 6;

		private Crop(BlockBehaviour.Properties properties) {
			super(properties);
		}

		@Override
		protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
			return SHAPE;
		}

		@Override
		protected boolean mayPlaceOn(BlockState ground, BlockGetter level, BlockPos pos) {
			return ground.is(SOIL);
		}

		@Override
		protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
			if (random.nextInt(SPREAD_ODDS) != 0 || level.getMaxLocalRawBrightness(pos) > DIM) {
				return;
			}
			int around = 0;
			for (BlockPos near : BlockPos.betweenClosed(pos.offset(-3, -1, -3), pos.offset(3, 1, 3))) {
				if (level.getBlockState(near).is(this) && ++around >= CROWDED) {
					return;
				}
			}
			BlockPos to = pos.offset(random.nextInt(3) - 1, random.nextInt(3) - 1, random.nextInt(3) - 1);
			if (level.isEmptyBlock(to) && state.canSurvive(level, to)) {
				level.setBlockAndUpdate(to, state);
			}
		}
	}

	private CavernPlants() {
	}

	/** Has to come before anything asks for a block of the terrain. */
	static void init() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.NATURAL_BLOCKS).register(tab -> ITEMS.values().forEach(tab::accept));
	}

	/** One of the plants, such as "plump_helmet". */
	public static Item item(String name) {
		Item item = ITEMS.get(name);
		if (item == null) {
			throw new IllegalArgumentException("No plant " + name);
		}
		return item;
	}

	private static void plant(String name, Item.Properties properties) {
		Block block = Blocks.register(ResourceKey.create(Registries.BLOCK, id(name)), Crop::new,
			BlockBehaviour.Properties.ofFullCopy(Blocks.BROWN_MUSHROOM).lightLevel(state -> 0).randomTicks());
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		BlockItem item = new BlockItem(block, properties.useBlockDescriptionPrefix().setId(key));
		item.registerBlocks(Item.BY_BLOCK, item);
		ITEMS.put(name, Registry.register(BuiltInRegistries.ITEM, key, item));
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}
}
