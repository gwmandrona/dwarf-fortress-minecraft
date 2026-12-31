package io.github.gwmandrona.dfworlds.rune;

import java.util.Random;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** With cheats: /df rune learn makes every rune certain, /df rune gear gives what a carver needs, /df rune stone tells where the nearest old stone is. */
final class RuneCommands {
	private RuneCommands() {}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("df").then(Commands.literal("rune").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
			.then(Commands.literal("learn").executes(c -> {
				learnAll(c.getSource().getPlayerOrException());
				return 1;
			}))
			.then(Commands.literal("gear").executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				Random random = new Random();
				give(player, new ItemStack(Runes.CHISEL));
				give(player, new ItemStack(Items.LAPIS_LAZULI, 32));
				give(player, new ItemStack(Runes.STONE_ITEM, 4));
				give(player, Runes.inscribe(player.level(), new ItemStack(Items.IRON_SWORD), random));
				give(player, Runes.inscribe(player.level(), new ItemStack(Items.IRON_CHESTPLATE), random));
				for (int i = 0; i < 5; i++) give(player, RubbingItem.create(player.level(), random));
				return 1;
			}))
			.then(Commands.literal("stone").executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				BlockPos nearest = Runestones.Placed.of(player.level()).stones().values().stream().min(java.util.Comparator.comparingDouble(pos -> pos.distSqr(player.blockPosition()))).orElse(null);
				c.getSource().sendSuccess(() -> Component.literal(nearest == null ? "There is none yet. Walk around a little." : "The nearest one stands at " + nearest.toShortString() + "."), false);
				return nearest == null ? 0 : 1;
			})))));
	}

	static void learnAll(ServerPlayer player) {
		Runebook.change(player, cipher -> {
			for (Sense sense : Sense.values()) cipher.teach(sense);
			for (Sense power : Sense.of(Sense.Kind.POWER)) cipher.teachFeud(power);
			return cipher.teachDirection();
		});
	}

	private static void give(ServerPlayer player, ItemStack stack) { player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY); }
}
