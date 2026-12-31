package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.hunt.HuntScenes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Reads the journal's page on beasts in a real client, cuts one up, follows tracks, and takes pictures. */
public class HuntClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> {
			client.getWindow().setWindowed(1920, 1080);
			client.options.renderDistance().set(8);
		});
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "difficulty normal", "gamerule advance_time false", "gamerule spawn_mobs false", "time set 4000", "kill @e[type=!player]"}) {
				game.getServer().runCommand(command);
			}
			game.getServer().runOnServer(server -> HuntScenes.clear(player(server)));
			context.waitTicks(100);
			game.getServer().runOnServer(server -> HuntScenes.kill(player(server)));
			context.waitTicks(60);
			check(game.getServer().computeOnServer(server -> HuntScenes.isLying(player(server))), "the body is gone");
			picture(context, "hunt-body");
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(4);
			check(game.getServer().computeOnServer(server -> HuntScenes.hasParts(player(server))), "nothing was cut out");
			picture(context, "hunt-cut");

			game.getServer().runOnServer(server -> HuntScenes.learn(player(server)));
			context.waitTicks(5);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			InterfaceClientTest.openTab(context, JournalScreen.Tab.BEASTS);
			context.waitTicks(10);
			context.waitFor(client -> ((JournalScreen) client.gui.screen()).beasts().rows() > 9);
			picture(context, "hunt-page");
			for (String id : context.computeOnClient(client -> ((JournalScreen) client.gui.screen()).beasts().idsForTest())) {
				context.runOnClient(client -> ((JournalScreen) client.gui.screen()).beasts().chooseForTest(id));
				context.waitTicks(3);
				if (id.equals("zombie") || id.equals("dragon") || id.startsWith("lone:")) picture(context, "hunt-page-" + id.replace(':', '-'));
			}
			context.runOnClient(client -> client.gui.screen().onClose());

			game.getServer().runOnServer(server -> HuntScenes.track(player(server)));
			context.waitTicks(20);
			context.getInput().holdKey(options -> options.keyShift);
			context.waitTicks(35);
			picture(context, "hunt-tracks");
			context.getInput().releaseKey(options -> options.keyShift);
			game.getServer().runOnServer(server -> HuntScenes.lure(player(server)));
			context.waitTicks(70);
			picture(context, "hunt-bait");
		}
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static void picture(ClientGameTestContext context, String name) { context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()); }
}
