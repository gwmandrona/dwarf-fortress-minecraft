package io.github.gwmandrona.dfworlds.alchemy;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.creature.CreatureModule;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Role;
import io.github.gwmandrona.dfworlds.creature.Skill;
import io.github.gwmandrona.dfworlds.creature.SkillLevels;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.item.v1.ItemComponentTooltipProviderRegistry;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Alchemy: the alembic, what comes out of it, and what the world knows about it. Pictures, names and recipes come from tools/make_alchemy.py. */
public final class Alchemy {
	private static final int GREAT = 100;

	private static final Map<Form, Item> BREWS = new EnumMap<>(Form.class);
	private static final Map<String, Rules> RULES = new HashMap<>();

	public static final Block ALEMBIC = Blocks.register(ResourceKey.create(Registries.BLOCK, id("alembic")), AlembicBlock::new,
		BlockBehaviour.Properties.ofFullCopy(Blocks.BREWING_STAND).lightLevel(state -> state.getValue(AlembicBlock.LIT) ? 11 : 0));
	static final BlockEntityType<AlembicBlockEntity> ALEMBIC_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, id("alembic"), FabricBlockEntityTypeBuilder.create(AlembicBlockEntity::new, ALEMBIC).build());
	public static final Item ALEMBIC_ITEM = register("alembic", p -> new BlockItem(ALEMBIC, p), new Item.Properties().useBlockDescriptionPrefix());
	/** What great beasts have in their veins. */
	public static final Item ICHOR = register("beast_ichor", Item::new, new Item.Properties().rarity(Rarity.RARE));
	/** A recipe that somebody wrote down long ago. */
	public static final Item PAGE = register("alchemists_page", PageItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

	private Alchemy() {}

	public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path); }

	private static Item register(String name, Function<Item.Properties, Item> maker, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, maker.apply(properties.setId(key)));
	}

	/** Has to come before anything asks for an item of the mod. */
	public static void initItems() {
		((BlockItem) ALEMBIC_ITEM).registerBlocks(Item.BY_BLOCK, ALEMBIC_ITEM);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("brew"), Vial.TYPE);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("coating"), Vial.COATING);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("alchemists_page"), PageItem.TYPE);
		Consumable rub = Consumables.defaultDrink().animation(ItemUseAnimation.BRUSH).sound(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(SoundEvents.HONEY_BLOCK_SLIDE)).build();
		for (Form form : Form.values()) {
			Item.Properties properties = new Item.Properties().stacksTo(16);
			if (form == Form.DRAUGHT) properties.component(DataComponents.CONSUMABLE, Consumables.DEFAULT_DRINK).usingConvertsTo(Items.GLASS_BOTTLE);
			if (form == Form.SALVE) properties.component(DataComponents.CONSUMABLE, rub);
			BREWS.put(form, register("brewed_" + form.name().toLowerCase(Locale.ROOT), p -> new BrewItem(form, p), properties));
		}
		Powers.init();
		ThrownFlask.init();
		ItemCoats.init();
		Brewing.init();
		ItemComponentTooltipProviderRegistry.addFirst(Vial.COATING);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FUNCTIONAL_BLOCKS).register(tab -> tab.accept(ALEMBIC_ITEM));
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(tab -> tab.accept(ICHOR));
		// Before anything else that somebody could do with a person or an animal.
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
			player instanceof ServerPlayer healer && !player.isSpectator() && entity instanceof LivingEntity patient && BrewItem.rub(healer, hand, patient) ? InteractionResult.SUCCESS : InteractionResult.PASS);
	}

	public static void init() {
		AlchemyPayloads.register();
		Workbench.init();
		Poisoners.init();
		Orders.init();
		AlchemyCommands.init();
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Mob beast && beast.level() instanceof ServerLevel level && MobRoles.of(beast) == Role.BEAST && beast.getMaxHealth() >= GREAT && beast.getKillCredit() instanceof ServerPlayer) {
				beast.spawnAtLocation(level, new ItemStack(ICHOR, 2 + level.getRandom().nextInt(3)));
			}
		});
	}

	public static Item item(Form form) { return BREWS.get(form); }

	/** How alchemy works here. Every dimension of a world has the same rules. */
	public static synchronized Rules rules(ServerLevel level) { return RULES.computeIfAbsent(worldName(level), Rules::new); }

	/** What decides on everything that differs from world to world. */
	public static String worldName(ServerLevel level) {
		return StoryModule.storyOf(level).or(() -> StoryModule.storyOf(level.getServer().overworld())).map(story -> story.world().name()).orElseGet(() -> "seed " + level.getServer().overworld().getSeed());
	}

	/** The name of an item as the lists of substances have it. */
	public static String nameOf(ItemStack stack) {
		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return id.getNamespace().equals(Identifier.DEFAULT_NAMESPACE) ? id.getPath() : id.toString();
	}

	public static ItemStack stackOf(String item) { return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(item))); }

	/** Null if there is nothing in it. */
	public static Substance substanceOf(ItemStack stack) { return stack.isEmpty() ? null : Substance.of(nameOf(stack)); }

	/** What a skilled alchemist adds to the time that brews last. */
	static double bonus(ServerPlayer player) { return CreatureModule.isDfLevel(player.level()) ? PlayerSkills.of(player).bonus(Skill.ALCHEMIST) : 0; }

	/** From 0 to 1, for a legendary one. */
	static double share(ServerPlayer player) { return Math.min(1, PlayerSkills.of(player).level(Skill.ALCHEMIST) / (double) SkillLevels.LEGENDARY); }

	/** Whether alchemy may hurt whoever tries it. */
	static boolean isRisky(ServerLevel level) { return level.getGameRules().get(WorldSettings.ALCHEMY); }

	/** A new character of the same player knows nothing of this. */
	public static void forget(ServerPlayer player) {
		Notebook.forget(player);
		Brewing.forget(player);
	}
}
