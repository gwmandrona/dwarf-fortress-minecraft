package io.github.gwmandrona.dfworlds.coin;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.coin.Coins.Coin;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** The coins and the pouch as items. Their pictures and names come from tools/make_coins.py. */
public final class Mint {
	private static final Map<Coin, Item> COINS = new EnumMap<>(Coin.class);

	static {
		for (Coin coin : Coin.values()) {
			COINS.put(coin, register(Identifier.parse(coin.item()).getPath(), Item::new, new Item.Properties().fireResistant()));
		}
	}

	/** Money that is tied up in a bag, so that it can lie in a chest or change hands. */
	public static final Item POUCH = register("coin_pouch", PouchItem::new, new Item.Properties().stacksTo(1).fireResistant());
	/** What a pouch holds, in copper. */
	static final DataComponentType<Integer> HOLDS = DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build();
	/** On a purse that somebody lost when they died: it goes into the purse of whoever picks it up. */
	static final DataComponentType<String> LOST = DataComponentType.<String>builder().persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8).build();

	private Mint() {
	}

	static void init() {
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("holds"), HOLDS);
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("lost_by"), LOST);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(tab -> COINS.values().forEach(tab::accept));
	}

	static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path);
	}

	private static Item register(String name, Function<Item.Properties, Item> maker, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, maker.apply(properties.setId(key)));
	}

	public static Item item(Coin coin) {
		return COINS.get(coin);
	}

	/** Which coin this is, or null for anything else. */
	public static Coin coinOf(ItemStack stack) {
		for (Map.Entry<Coin, Item> entry : COINS.entrySet()) {
			if (stack.is(entry.getValue())) {
				return entry.getKey();
			}
		}
		return null;
	}

	public static boolean isCoin(ItemStack stack) {
		return coinOf(stack) != null;
	}

	/** Coins as they lie on the ground or in a chest. @param people who struck them, or an empty string */
	public static ItemStack coins(Coins.Pile pile, String people) {
		ItemStack stack = new ItemStack(item(pile.coin()), pile.count());
		if (!people.isBlank()) {
			stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Struck by " + people).withStyle(ChatFormatting.GRAY))));
		}
		return stack;
	}

	/** What a stack is worth in copper: coins, or a pouch of them. */
	public static int worth(ItemStack stack) {
		Coin coin = coinOf(stack);
		return coin != null ? coin.worth() * stack.getCount() : stack.is(POUCH) ? stack.getOrDefault(HOLDS, 0) : 0;
	}

	/** A pouch that stays shut until somebody uses it. */
	public static ItemStack pouch(int copper) {
		ItemStack pouch = new ItemStack(POUCH);
		pouch.set(HOLDS, copper);
		return pouch;
	}

	/** Everything somebody carried when they died. */
	public static ItemStack lostPurse(int copper, String owner) {
		ItemStack purse = pouch(copper);
		purse.set(LOST, owner);
		purse.set(DataComponents.CUSTOM_NAME, Component.literal("Purse of " + owner).withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GOLD)));
		return purse;
	}

	static boolean isLoose(ItemStack stack) {
		return isCoin(stack) || stack.is(POUCH) && stack.has(LOST);
	}
}
