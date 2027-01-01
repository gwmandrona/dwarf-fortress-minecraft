package io.github.gwmandrona.dfworlds.doom;

import com.mojang.serialization.Codec;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.story.Threat;
import java.util.List;
import java.util.function.Function;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

/** The great threat of a world: what belongs to it that can be held or stood on. Who it is comes from history, see {@link Doom}, and {@link Threat} plays it. */
public final class DoomModule {
	/** What feeds the threat from each foothold. It can only be broken once nobody guards it. */
	public static final Block HEART = Blocks.register(ResourceKey.create(Registries.BLOCK, id("doom_heart")), Block::new,
		BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(5, 1200).lightLevel(state -> 13).sound(BlockSoundSets.AMETHYST_BLOCK).noOcclusion().noLootTable());
	/** What is left of a heart. */
	public static final Item SHARD = register("doom_shard", new Item.Properties().stacksTo(16).rarity(Rarity.RARE).fireResistant());
	/** What can lay the threat to rest. */
	public static final Item TOKEN = register("doom_token", new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant());
	/** What a herald wrote down, or carried for its master. */
	public static final Item PAGE = register("doom_page", new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));

	/** The threat that a token was made for. */
	public static final DataComponentType<Integer> MADE_FOR = DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT).build();

	private DoomModule() {}

	private static Identifier id(String path) { return Identifier.fromNamespaceAndPath(DfWorldsMod.MOD_ID, path); }

	private static Item register(String name, Item.Properties properties) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, new Item(properties.setId(key)));
	}

	/** Has to come before anything asks for an item of the mod. */
	public static void initItems() {
		Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, id("doom"), MADE_FOR);
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.INGREDIENTS).register(tab -> tab.accept(SHARD));
	}

	public static void init() {
		DoomSky.register();
		Threat.init();
		UseItemCallback.EVENT.register((player, level, hand) -> {
			ItemStack held = player.getItemInHand(hand);
			if (!held.is(SHARD) && !held.is(PAGE)) return InteractionResult.PASS;
			if (player instanceof ServerPlayer user) Threat.use(user, held);
			return InteractionResult.SUCCESS;
		});
	}

	public static ItemStack token(Doom doom) {
		ItemStack token = new ItemStack(TOKEN);
		String about = doom.origin().tokenAbout();
		token.set(MADE_FOR, doom.id());
		token.set(DataComponents.ITEM_NAME, Component.literal(doom.origin().token()));
		token.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(Character.toUpperCase(about.charAt(0)) + about.substring(1) + ".").withStyle(ChatFormatting.GRAY),
			Component.literal("Lay it on the altar at the seat of " + doom.title() + ".").withStyle(ChatFormatting.GRAY))));
		return token;
	}
}
