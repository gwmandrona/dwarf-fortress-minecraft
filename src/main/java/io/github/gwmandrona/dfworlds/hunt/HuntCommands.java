package io.github.gwmandrona.dfworlds.hunt;

import java.util.Random;
import net.minecraft.util.Prediction;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.ItemStack;

/** With cheats: /df hunt learn fills the bestiary, /df hunt gear gives what a hunter needs, /df hunt parts gives every part. */
final class HuntCommands {
	private HuntCommands() {}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("df").then(Commands.literal("hunt").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
			.then(Commands.literal("learn").executes(c -> {
				learnAll(c.getSource().getPlayerOrException());
				return 1;
			}))
			.then(Commands.literal("gear").executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				give(player, new ItemStack(Hunt.KNIFE));
				give(player, new ItemStack(Hunt.MEAT_BAIT, 8));
				give(player, new ItemStack(Hunt.GREEN_BAIT, 8));
				give(player, HuntersPage.create(player.level(), new Random()));
				return 1;
			}))
			.then(Commands.literal("parts").executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				for (Part part : Part.values()) give(player, new ItemStack(Hunt.item(part), part == Part.SINEW ? 16 : 4));
				return 1;
			})))));
	}

	static void learnAll(ServerPlayer player) {
		HuntersBook.change(player, book -> {
			for (Species species : Species.ALL) species.facts().forEach(fact -> book.learn(species, fact));
			for (Species species : HuntersPage.alone(player.level())) species.facts().forEach(fact -> book.learn(species, fact));
			return null;
		});
	}

	private static void give(ServerPlayer player, ItemStack stack) {
		player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
	}
}
