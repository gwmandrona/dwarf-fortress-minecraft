package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.ship.ShipScenes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Looks at the ships from outside and inside, walks about on deck, sails, and takes pictures. */
public class ShipClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 2000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule advance_weather false"}) {
				game.getServer().runCommand(command);
			}
			game.getServer().runOnServer(server -> ShipScenes.toSea(player(server)));
			context.waitTicks(200);
			for (String kind : new String[] {"CUTTER", "COG", "CARRACK"}) {
				game.getServer().runOnServer(server -> ShipScenes.launch(player(server), kind));
				context.waitTicks(40);
				int i = 0;
				for (double[] view : new double[][] {{1.1, 0.35, 0.9}, {-1.0, 0.7, -0.9}, {0.2, 1.3, -0.4}}) {
					game.getServer().runOnServer(server -> ShipScenes.view(player(server), view[0], view[1], view[2]));
					context.waitTicks(30);
					picture(context, "ship-" + kind.toLowerCase() + "-" + ++i);
				}
			}
			// On board: at the helm, on deck, and in the hold.
			game.getServer().runOnServer(server -> ShipScenes.aboard(player(server), "helm"));
			context.waitTicks(20);
			picture(context, "ship-helm");
			context.getInput().holdKeyFor(options -> options.keyUse, 2);
			context.waitTicks(5);
			for (int press = 0; press < 3; press++) {
				context.getInput().holdKeyFor(options -> options.keyUp, 3);
				context.waitTicks(5);
			}
			context.waitTicks(160);
			picture(context, "ship-sailing");
			System.out.println("Ship: " + game.getServer().computeOnServer(server -> ShipScenes.report(player(server))));
			context.getInput().holdKeyFor(options -> options.keyJump, 2);
			context.waitTicks(10);
			game.getServer().runOnServer(server -> ShipScenes.aboard(player(server), "deck"));
			context.waitTicks(20);
			picture(context, "ship-deck");
			context.getInput().holdKeyFor(options -> options.keyUp, 30);
			System.out.println("Ship: " + game.getServer().computeOnServer(server -> ShipScenes.report(player(server))));
			picture(context, "ship-deck-walked");
			game.getServer().runOnServer(server -> ShipScenes.aboard(player(server), "hold"));
			context.waitTicks(20);
			picture(context, "ship-hold");
		}
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void picture(ClientGameTestContext context, String name) { context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()); }
}
