package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.kitchen.KitchenPayloads.Deed;
import io.github.gwmandrona.dfworlds.kitchen.KitchenScenes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Cooks at a pot in a real client, reads the cookbook, looks at a laid table, and takes pictures. */
public class KitchenClientTest implements FabricClientGameTest {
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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "difficulty normal", "gamerule advance_time false", "gamerule spawn_mobs false", "time set 6000"}) {
				game.getServer().runCommand(command);
			}
			game.getServer().runOnServer(server -> KitchenScenes.kitchen(player(server)));
			context.waitTicks(200);
			context.runOnClient(client -> client.gui.hud.toggle());
			context.waitTicks(5);
			picture(context, "kitchen-room");
			game.getServer().runOnServer(server -> KitchenScenes.guests(player(server)));
			context.waitTicks(40);
			picture(context, "kitchen-table");
			context.runOnClient(client -> client.gui.hud.toggle());

			game.getServer().runOnServer(server -> KitchenScenes.cook(player(server)));
			context.waitForScreen(KitchenScreen.class);
			// Until the news about new recipes is gone.
			context.waitTicks(240);
			picture(context, "kitchen-empty");
			context.runOnClient(client -> screen(client).openForTest(KitchenScreen.Page.COOKBOOK, 2));
			context.waitTicks(3);
			picture(context, "kitchen-cookbook");
			context.runOnClient(client -> {
				screen(client).openForTest(KitchenScreen.Page.POT, -1);
				screen(client).actForTest(Deed.FILL, 0, "human.stew");
			});
			context.waitTicks(5);
			check(context.computeOnClient(client -> screen(client).potForTest().parts().size()) == 3, "the pot did not take three things");
			picture(context, "kitchen-filled");
			context.runOnClient(client -> screen(client).actForTest(Deed.COOK, 0, ""));
			context.waitTicks(100);
			picture(context, "kitchen-cooking");
			context.waitTicks(130);
			check(!context.computeOnClient(client -> screen(client).potForTest().made().isEmpty()), "nothing came out");
			picture(context, "kitchen-done");
			context.runOnClient(client -> screen(client).actForTest(Deed.COLLECT, 0, ""));
			context.waitTicks(3);
			context.runOnClient(client -> client.gui.screen().onClose());
			context.runOnClient(client -> KitchenScreen.openBook());
			context.waitForScreen(KitchenScreen.class);
			context.runOnClient(client -> client.gui.screen().onClose());
		}
	}

	private static KitchenScreen screen(net.minecraft.client.Minecraft client) { return (KitchenScreen) client.gui.screen(); }

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static void picture(ClientGameTestContext context, String name) { context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()); }
}
