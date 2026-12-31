package io.github.gwmandrona.dfworlds.kitchen;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Cooking and brewing: the pot, the cask, the feast table, and what comes of them. Nobody ever has to eat well. Whoever does
 * has a small advantage for a long time. Pictures, names and recipes come from tools/make_kitchen.py.
 */
public final class Cookery {
	public static final Block POT = block("cooking_pot", PotBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.CAULDRON).lightLevel(state -> state.getValue(PotBlock.LIT) ? 12 : 0));
	public static final Block CASK = block("cask", CaskBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.BARREL).noOcclusion());
	public static final Block TABLE = block("feast_table", FeastTableBlock::new, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).noOcclusion());
	static final BlockEntityType<PotBlockEntity> POT_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("cooking_pot"), FabricBlockEntityTypeBuilder.create(PotBlockEntity::new, POT).build());
	static final BlockEntityType<CaskBlockEntity> CASK_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("cask"), FabricBlockEntityTypeBuilder.create(CaskBlockEntity::new, CASK).build());
	public static final BlockEntityType<FeastTableBlockEntity> TABLE_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("feast_table"), FabricBlockEntityTypeBuilder.create(FeastTableBlockEntity::new, TABLE).build());
	public static final Item POT_ITEM = register("cooking_pot", p -> new BlockItem(POT, p), new Item.Properties().useBlockDescriptionPrefix());
	public static final Item CASK_ITEM = register("cask", p -> new BlockItem(CASK, p), new Item.Properties().useBlockDescriptionPrefix());
	public static final Item TABLE_ITEM = register("feast_table", p -> new BlockItem(TABLE, p), new Item.Properties().useBlockDescriptionPrefix());
	/** Any dish. Which one is in its {@link Serving}. */
	public static final Item MEAL = register("meal", MealItem::new, new Item.Properties().stacksTo(16).food(new FoodProperties(6, 7, true)));
	/** Any drink from a cask. Which one is in its {@link Pour}. */
	public static final Item DRINK = register("cask_drink", DrinkItem::new, new Item.Properties().stacksTo(16).component(DataComponents.CONSUMABLE, Consumables.DEFAULT_DRINK).usingConvertsTo(Items.GLASS_BOTTLE).craftRemainder(Items.GLASS_BOTTLE));
	/** A recipe that somebody wrote down. */
	public static final Item PAGE = register("cooks_page", CooksPage::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

	private Cookery() {}

	public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path); }

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> maker, BlockBehaviour.Properties properties) { return Blocks.register(ResourceKey.create(Registries.BLOCK, id(name)), maker, properties); }

	private static Item register(String name, Function<Item.Properties, Item> maker, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		Item item = Registry.register(BuiltInRegistries.ITEM, key, maker.apply(properties.setId(key)));
		if (item instanceof BlockItem block) block.registerBlocks(Item.BY_BLOCK, item);
		return item;
	}

	/** Has to come before anything asks for an item of the mod. */
	public static void initItems() {
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("serving"), Serving.TYPE);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("pour"), Pour.TYPE);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("cooks_page"), CooksPage.TYPE);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("cask"), CaskBlockEntity.CONTENT);
		Boons.init();
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(tab -> List.of(POT_ITEM, CASK_ITEM, TABLE_ITEM).forEach(tab::accept));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(tab -> {
			for (Recipe recipe : Recipe.KNOWN) tab.accept(plate(recipe.dish(List.of()), 0, 0, "", 1));
			for (Liquor liquor : Liquor.values()) tab.accept(bottle(new Pour(liquor, Age.OLD, "", "", 0), 1));
		});
	}

	public static void init() {
		KitchenPayloads.register();
		Stove.init();
		Orders.init();
		FeastTableBlockEntity.init();
		KitchenCommands.init();
	}

	/** The clock that food and drink go by. Nights that people sleep through count. */
	public static long clock(Level level) { return Math.max(0, level.getDefaultClockTime()); }

	/** @param cooked in quarters of a day */
	static ItemStack plate(Dish dish, long cooked, int skill, String cook, int count) {
		ItemStack stack = new ItemStack(MEAL, count);
		stack.set(Serving.TYPE, new Serving(dish, cooked, skill, cook));
		stack.set(DataComponents.FOOD, new FoodProperties(dish.filling(), dish.filling() * 1.4F, true));
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(dish.style().name().toLowerCase(java.util.Locale.ROOT)), List.of(dish.color())));
		return stack;
	}

	/** Just made by somebody of the town, or by nobody in particular. */
	public static ItemStack plate(ServerLevel level, Dish dish, int count) { return plate(dish, clock(level) / Freshness.QUARTER, 0, "", count); }

	public static ItemStack bottle(Pour pour, int count) {
		ItemStack stack = new ItemStack(DRINK, count);
		stack.set(Pour.TYPE, pour);
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(pour.liquor().color())));
		return stack;
	}

	/** The name of an item as the lists of the kitchen have it. */
	static String nameOf(ItemStack stack) { return Alchemy.nameOf(stack); }

	/** Null for what nobody cooks with. */
	public static Ingredient ingredientOf(ItemStack stack) { return stack.isEmpty() ? null : Ingredient.of(nameOf(stack)); }

	/** The dish that a town is known for. */
	public static Recipe dishOf(ServerLevel level, StoryLevel.PlacedSite place, String people) {
		return Recipe.local(Alchemy.worldName(level), place.site().id(), io.github.gwmandrona.dfworlds.story.Names.title(place.site().name()), people);
	}

	/** Tenths that this player adds to the time their dishes work. */
	static int skill(ServerPlayer player) { return CreatureModule.isDfLevel(player.level()) ? (int) Math.floor(PlayerSkills.of(player).bonus(Skill.COOK) * 10) : 0; }

	/** From 0 to 1, for a legendary one. */
	static double share(ServerPlayer player) { return Math.min(1, PlayerSkills.of(player).level(Skill.COOK) / (double) SkillLevels.LEGENDARY); }

	static StoryLevel storyOf(ServerLevel level) { return StoryModule.storyOf(level).orElse(null); }

	/** A new character of the same player knows nothing of this. */
	public static void forget(ServerPlayer player) {
		Cookbook.forget(player);
		Boons.forget(player);
	}
}
