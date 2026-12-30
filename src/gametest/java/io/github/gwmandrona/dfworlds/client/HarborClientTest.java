package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.ship.HarborScenes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;

/** Looks at the harbors of a town and of a hamlet in The Realms of Soul, and takes pictures. */
public class HarborClientTest implements FabricClientGameTest {
	private static final double[][][] LARGE = {{{44, 26, 62}, {0, 2, -2}}, {{-46, 14, 34}, {-4, 4, -8}}, {{4, 3, 30}, {-4, 6, -12}}, {{-12, 3, 2}, {14, 4, -8}}, {{10, 50, 40}, {0, 0, -10}}, {{0, 24, -60}, {0, 3, 10}}};
	private static final double[][][] SMALL = {{{24, 12, 34}, {0, 2, -2}}, {{-8, 3, 16}, {0, 3, -8}}, {{12, 16, -34}, {0, 2, 4}}};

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
			show(context, game, 116, "town", LARGE);
			show(context, game, 54, "hamlet", SMALL);
			show(context, game, 136, "goblins", new double[][][] {LARGE[0], LARGE[2]});
			show(context, game, 178, "dwarves", new double[][][] {SMALL[0]});
			show(context, game, 89, "ruin", new double[][][] {LARGE[0], LARGE[3]});
		}
	}

	private static void show(ClientGameTestContext context, TestSingleplayerContext game, int site, String name, double[][][] views) {
		for (int i = 0; i < views.length; i++) {
			double[][] view = views[i];
			game.getServer().runOnServer(server -> HarborScenes.view(server.getPlayerList().getPlayers().getFirst(), site, view[0], view[1]));
			context.waitTicks(i == 0 ? 300 : 40);
			context.takeScreenshot(TestScreenshotOptions.of("harbor-" + name + "-" + (i + 1)).disableCounterPrefix());
		}
	}
}
