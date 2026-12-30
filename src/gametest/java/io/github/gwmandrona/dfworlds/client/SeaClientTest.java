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

/** Waits for a trading ship in a harbor, and talks to the harbormaster and the captain. */
public class SeaClientTest implements FabricClientGameTest {
	private static final int TOWN = 116;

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
			with(game, player -> {
				SeaScenes.prepare(player);
				HarborScenes.view(player, TOWN, new double[] {30, 16, 52}, new double[] {0, 3, 38});
			});
			context.waitTicks(240);
			with(game, player -> SeaScenes.expect(player, TOWN, 95));
			context.waitTicks(200);
			System.out.println("Ship: " + tell(game));
			picture(context, "sea-arriving");
			context.waitTicks(300);
			System.out.println("Ship: " + tell(game));
			context.waitTicks(500);
			System.out.println("Ship: " + tell(game));
			picture(context, "sea-moored");
			with(game, player -> {
				SeaScenes.rich(player);
				SeaScenes.besideMaster(player, TOWN);
			});
			context.waitTicks(60);
			with(game, player -> SeaScenes.look(player, SeaScenes.master(player)));
			context.waitTicks(10);
			picture(context, "sea-master");
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(10);
			picture(context, "sea-master-talk");
			with(game, player -> io.github.gwmandrona.dfworlds.ship.Harbormaster.replied(player, SeaScenes.master(player), "port.freight"));
			context.waitTicks(10);
			picture(context, "sea-master-freight");
			with(game, player -> io.github.gwmandrona.dfworlds.ship.Harbormaster.replied(player, SeaScenes.master(player), "port.buy.COG"));
			context.waitTicks(10);
			picture(context, "sea-master-bought");
			context.runOnClient(client -> client.setScreenAndShow(null));
			with(game, player -> HarborScenes.view(player, TOWN, new double[] {34, 18, 46}, new double[] {4, 2, 14}));
			context.waitTicks(40);
			picture(context, "sea-harbor-busy");
			with(game, player -> {
				SeaScenes.expect(player, TOWN, 600);
				SeaScenes.above(player, 600);
			});
			context.waitTicks(260);
			int view = 0;
			for (double[] at : new double[][] {{34, 13, 26}, {-22, 20, -34}, {13, 9, 0}}) {
				with(game, player -> SeaScenes.beside(player, at[0], at[1], at[2]));
				context.waitTicks(20);
				picture(context, "sea-trader-" + ++view);
			}
			System.out.println("Ship: " + tell(game));
		} finally {
			DfWorldsMod.startIn(before);
		}
	}

	private static String tell(TestSingleplayerContext game) { return game.getServer().computeOnServer(server -> SeaScenes.voyage(server.getPlayerList().getPlayers().getFirst())); }

	private static void with(TestSingleplayerContext game, Consumer<ServerPlayer> then) { game.getServer().runOnServer(server -> then.accept(server.getPlayerList().getPlayers().getFirst())); }

	private static void picture(ClientGameTestContext context, String name) { context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()); }
}
