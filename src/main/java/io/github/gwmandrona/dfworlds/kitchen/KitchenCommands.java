package io.github.gwmandrona.dfworlds.kitchen;

import io.github.gwmandrona.dfworlds.alchemy.Alchemy;
import io.github.gwmandrona.dfworlds.story.Goods;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import java.util.List;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** /df cook: opens the cookbook, and with cheats gives recipes, ingredients, old drinks and a table full of food to try out. */
final class KitchenCommands {
	private static final List<String> PANTRY = List.of("beef", "porkchop", "cod", "wheat", "potato", "carrot", "brown_mushroom", "apple", "sweet_berries", "egg", "sugar", "dfworlds:plump_helmet", "dfworlds:cave_wheat", "dfworlds:sweet_pod", "dfworlds:quarry_bush");

	private KitchenCommands() {}

	private interface Gift {
		void to(ServerPlayer player);
	}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
			var cook = Commands.literal("cook").executes(c -> {
				KitchenPayloads.sendBook(c.getSource().getPlayerOrException(), true);
				return 1;
			});
			cook.then(gift("learn", KitchenCommands::learnAll)).then(gift("pantry", KitchenCommands::pantry)).then(gift("vintage", KitchenCommands::vintage)).then(gift("feast", KitchenCommands::feast));
			dispatcher.register(Commands.literal("df").then(cook));
		});
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<net.minecraft.commands.CommandSourceStack> gift(String name, Gift gift) {
		return Commands.literal(name).requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER))).executes(c -> {
			gift.to(c.getSource().getPlayerOrException());
			return 1;
		});
	}

	static void learnAll(ServerPlayer player) {
		Recipe.KNOWN.forEach(r -> Cookbook.learn(player, r, "Written in your cookbook"));
		StoryLevel story = Cookery.storyOf(player.level());
		if (story != null) story.placeAt(player.getBlockX(), player.getBlockZ()).ifPresent(p -> Cookbook.learn(player, Cookery.dishOf(player.level(), p, Goods.peopleOf(story.history(), p.site())), "Written in your cookbook"));
	}

	static void pantry(ServerPlayer player) {
		Stove.give(player, new ItemStack(Cookery.POT));
		Stove.give(player, new ItemStack(Cookery.CASK));
		Stove.give(player, new ItemStack(Cookery.TABLE));
		PANTRY.forEach(item -> Stove.give(player, Alchemy.stackOf(item).copyWithCount(16)));
		Stove.give(player, new ItemStack(Items.WATER_BUCKET));
		Stove.give(player, new ItemStack(Items.GLASS_BOTTLE, 16));
	}

	static void vintage(ServerPlayer player) {
		for (Liquor liquor : Liquor.values()) Stove.give(player, Cookery.bottle(new Pour(liquor, Age.VINTAGE, "", "", 0), 2));
	}

	static void feast(ServerPlayer player) {
		ServerLevel level = player.level();
		Stove.give(player, new ItemStack(Cookery.TABLE));
		for (int i = 0; i < 4; i++) Stove.give(player, Cookery.plate(level, Recipe.KNOWN.get(i * 4 % Recipe.KNOWN.size()).dish(List.of()), 6));
		Stove.give(player, Cookery.bottle(new Pour(Liquor.values()[0], Age.OLD, "", "", 0), 8));
	}
}
