package io.github.gwmandrona.dfworlds.hunt;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import java.util.EnumMap;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.item.v1.ItemComponentTooltipProviderRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

/** Hunting: what beasts are weak to, what can be learned about them, and what they leave. Pictures, names and recipes come from tools/make_hunt.py. */
public final class Hunt {
	private static final int SECOND = 20, HALF = 10;

	private static final Map<Part, Item> PARTS = new EnumMap<>(Part.class);
	public static final Item KNIFE = register("skinning_knife", Item::new, new Item.Properties().durability(250));
	public static final Item MEAT_BAIT = register("meat_bait", p -> new BaitItem(Species.Diet.MEAT, p), new Item.Properties().stacksTo(16));
	public static final Item GREEN_BAIT = register("green_bait", p -> new BaitItem(Species.Diet.GREEN, p), new Item.Properties().stacksTo(16));
	/** What a hunter wrote down long ago. */
	public static final Item PAGE = register("hunters_page", HuntersPage::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

	private Hunt() {}

	public static Identifier id(String path) { return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path); }

	private static Item register(String name, Function<Item.Properties, Item> maker, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, maker.apply(properties.setId(key)));
	}

	/** Has to come before anything asks for an item of the mod. */
	public static void initItems() {
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("fitting"), Fitting.TYPE);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("hunters_page"), HuntersPage.TYPE);
		for (Part part : Part.values()) {
			PARTS.put(part, register(part.id(), p -> new PartItem(part, p), new Item.Properties().rarity(part == Part.GREAT_HEART ? Rarity.RARE : Rarity.COMMON)));
		}
		ItemComponentTooltipProviderRegistry.addFirst(Fitting.TYPE);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES).register(tab -> {
			tab.accept(KNIFE);
			tab.accept(MEAT_BAIT);
			tab.accept(GREEN_BAIT);
		});
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(tab -> PARTS.values().forEach(tab::accept));
	}

	public static void init() {
		Wounds.init();
		Baits.init();
		Carcasses.init();
		HuntPayloads.init();
		HuntCommands.init();
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			Baits.tick(level);
			for (ServerPlayer player : level.players()) {
				// Not all in the same tick.
				int now = player.tickCount + player.getId();
				if (now % SECOND == 0) {
					HuntersBook.watch(player);
					Fittings.tick(player);
				}
				if (now % HALF == 0) Tracks.follow(player);
			}
		});
	}

	public static Item item(Part part) { return PARTS.get(part); }
}
