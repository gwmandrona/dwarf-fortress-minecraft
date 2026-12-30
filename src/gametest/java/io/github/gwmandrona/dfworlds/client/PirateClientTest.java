package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.ship.HarborScenes;
import io.github.gwmandrona.dfworlds.ship.SeaScenes;
import io.github.gwmandrona.dfworlds.ship.ShipScenes;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Meets pirates at sea. */
public class PirateClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
		String before = DfWorldsMod.startingWorld();
		DfWorldsMod.startIn("built-in/realms_of_soul");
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
			with(game, SeaScenes::prepare);
			// Out at sea, with pirates.
			with(game, ShipScenes::toSea);
			context.waitTicks(200);
			with(game, player -> SeaScenes.hunted(player, "COG"));
			for (int i = 1; i <= 7; i++) {
				context.waitTicks(i == 1 ? 30 : 140);
				with(game, player -> {
					player.setHealth(player.getMaxHealth());
					SeaScenes.look(player, SeaScenes.raiderShip());
				});
				context.waitTicks(3);
				System.out.println("Ship: " + game.getServer().computeOnServer(server -> SeaScenes.pirates()));
				picture(context, "pirates-" + i);
			}
			// Both ships from outside.
			context.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_F1);
			with(game, player -> {
				player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
				ShipScenes.view(player, 1.1, 0.9, 0.9);
			});
			context.waitTicks(12);
			picture(context, "pirates-outside-1");
			with(game, player -> ShipScenes.view(player, -1.1, 0.7, 0.8));
			context.waitTicks(12);
			picture(context, "pirates-outside-2");
		} finally {
			DfWorldsMod.startIn(before);
		}
	}

	private static String tell(TestSingleplayerContext game) { return game.getServer().computeOnServer(server -> SeaScenes.voyage(server.getPlayerList().getPlayers().getFirst())); }

	private static void with(TestSingleplayerContext game, Consumer<ServerPlayer> then) { game.getServer().runOnServer(server -> then.accept(server.getPlayerList().getPlayers().getFirst())); }

	private static void picture(ClientGameTestContext context, String name) { context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()); }
}
