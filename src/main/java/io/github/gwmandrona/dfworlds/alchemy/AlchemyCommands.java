package io.github.gwmandrona.dfworlds.alchemy;

import java.util.Arrays;
import java.util.Locale;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import java.util.Optional;

/** /df brew: opens the notes, and with cheats gives brews and knowledge to try out. */
final class AlchemyCommands {
	private AlchemyCommands() {}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
			var brew = Commands.literal("brew").executes(c -> {
				AlchemyPayloads.showNotes(c.getSource().getPlayerOrException());
				return 1;
			});
			for (Form form : Form.values()) {
				var kind = Commands.literal(form.name().toLowerCase(Locale.ROOT)).requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)));
				for (Virtue virtue : Virtue.values()) {
					kind.then(Commands.literal(virtue.name().toLowerCase(Locale.ROOT)).executes(c -> {
						give(c.getSource().getPlayerOrException(), form, virtue);
						return 1;
					}));
				}
				brew.then(kind);
			}
			brew.then(Commands.literal("learn").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER))).executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				learnAll(player);
				AlchemyPayloads.showNotes(player);
				return 1;
			}));
			brew.then(Commands.literal("page").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER))).executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				Workbench.give(player, PageItem.create(player.level(), new java.util.Random()));
				return 1;
			}));
			dispatcher.register(Commands.literal("df").then(brew));
		});
	}

	static void learnAll(ServerPlayer player) {
		Notes notes = Notebook.of(player);
		java.util.Random random = new java.util.Random();
		for (Notes.Fact fact; (fact = notes.unknown(random)) != null;) notes.learn(Alchemy.rules(player.level()), fact);
		for (int e = 0; e < Rules.ESSENCES; e++) notes.learn(Alchemy.rules(player.level()), Notes.Fact.of(Notes.Kind.HEAT, e));
		Notebook.keep(player, notes);
	}

	static void give(ServerPlayer player, Form form, Virtue virtue) {
		int color = Arrays.stream(new int[] {0xD9534A, 0xE8963C, 0xE6D44E, 0x7CC457, 0x4FC4B8, 0x5B8DE0, 0xA874DC, 0xD8DCE4}).skip(virtue.ordinal() % 8).findFirst().orElseThrow();
		Brew brew = new Brew(form, virtue, Optional.empty(), Optional.empty(), 2, Grade.FINE, color);
		Workbench.give(player, BrewItem.stack(Vial.of(brew, 0), 4));
	}
}
