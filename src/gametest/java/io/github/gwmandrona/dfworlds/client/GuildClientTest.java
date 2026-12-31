package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.guild.Craft;
import io.github.gwmandrona.dfworlds.guild.GuildClientScenes;
import io.github.gwmandrona.dfworlds.guild.GuildScenes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Visits the houses of guilds in a real client, talks to a keeper, looks into the journal and opens a lock, and takes pictures. */
public class GuildClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> {
			client.getWindow().setWindowed(1920, 1080);
			client.options.renderDistance().set(8);
			client.options.gamma().set(1.0);
		});
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 5000", "gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false"}) {
				game.getServer().runCommand(command);
			}
			for (Craft craft : Craft.values()) {
				String name = "guild-" + craft.name().toLowerCase(java.util.Locale.ROOT);
				game.getServer().runOnServer(server -> GuildClientScenes.arrive(player(server), craft));
				context.runOnClient(client -> client.getWindow().setWindowed(320, 180));
				for (int waited = 0; !game.getServer().computeOnServer(server -> GuildClientScenes.isReady(player(server), craft)); waited++) {
					// Some towns have no level ground left.
					if (waited % 45 == 44) game.getServer().runOnServer(server -> GuildClientScenes.next(player(server), craft));
					context.waitTicks(10);
				}
				context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
				game.getServer().runOnServer(server -> GuildClientScenes.lookAtFront(player(server), craft));
				context.waitTicks(160);
				context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
				picture(context, name);
				game.getServer().runOnServer(server -> GuildClientScenes.lookInside(player(server), craft));
				context.waitTicks(80);
				context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
				picture(context, name + "-inside");
				if (craft == Craft.THIEVES) {
					game.getServer().runOnServer(server -> GuildClientScenes.lookBelow(player(server), craft));
					context.waitTicks(80);
					picture(context, name + "-below");
				}
				if (craft != Craft.ALCHEMISTS) continue;
				game.getServer().runOnServer(server -> GuildClientScenes.joinAndTalk(player(server), craft));
				context.waitForScreen(TalkScreen.class);
				context.waitTicks(10);
				picture(context, "guild-talk");
				context.runOnClient(client -> client.gui.screen().onClose());
			}

			game.getServer().runOnServer(server -> GuildClientScenes.belong(player(server)));
			context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			context.runOnClient(client -> ((JournalScreen) client.gui.screen()).open(JournalScreen.Tab.GUILDS));
			context.waitTicks(40);
			picture(context, "guild-journal");
			context.runOnClient(client -> client.gui.screen().onClose());

			game.getServer().runOnServer(server -> GuildClientScenes.atLock(player(server)));
			context.waitForScreen(LockScreen.class);
			for (int up = 0; up < 2; up++) push(context, game);
			context.waitTicks(12);
			check(context.computeOnClient(client -> client.gui.screen() instanceof LockScreen lock && lock.upForTest() == 2), "no pin holds");
			picture(context, "guild-lock");
			for (int round = 0; round < 7 && !game.getServer().computeOnServer(server -> GuildClientScenes.hasLoot(player(server))); round++) push(context, game);
			check(game.getServer().computeOnServer(server -> GuildClientScenes.hasLoot(player(server))), "the lock does not open");
			context.waitTicks(8);
			picture(context, "guild-lock-open");
		}
	}

	/** Presses the key for the next pin. */
	private static void push(ClientGameTestContext context, TestSingleplayerContext game) {
		int pin = game.getServer().computeOnServer(server -> GuildScenes.next(player(server)));
		if (pin >= 0) context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_1 + pin);
		context.waitTicks(6);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static void picture(ClientGameTestContext context, String name) { context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()); }
}
