package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.story.GrowthScenes;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Watches settlers build a village, comes back to a town that built a wall, and takes pictures. */
public class GrowthClientTest implements FabricClientGameTest {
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
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false"}) {
				game.getServer().runCommand(command);
			}
			int village = game.getServer().computeOnServer(server -> GrowthScenes.untilVillage(player(server).level()));
			game.getServer().runOnServer(server -> GrowthScenes.lookAt(player(server), village, 18, 22, 12));
			waitFor(context, game, 2400, level -> GrowthScenes.isBegun(level, village), "nobody begins to build the village");
			context.waitTicks(60);
			picture(context, "growth-camp");
			game.getServer().runOnServer(server -> GrowthScenes.lookAtWork(player(server), village));
			context.waitTicks(200);
			game.getServer().runOnServer(server -> System.out.println(GrowthScenes.people(player(server).level(), village)));
			waitFor(context, game, 1200, level -> GrowthScenes.hasBuilders(level, village), "nobody comes to build");
			// Until the dates in the chat fade.
			context.waitTicks(240);
			picture(context, "growth-builders");
			game.getServer().runOnServer(server -> GrowthScenes.hurry(player(server).level(), village, 500));
			context.waitTicks(60);
			picture(context, "growth-house-half");
			game.getServer().runOnServer(server -> {
				GrowthScenes.hurry(player(server).level(), village, 1_000_000);
				GrowthScenes.lookAt(player(server), village, 30, 36, 22);
				System.out.println("Village: " + GrowthScenes.state(player(server).level(), village));
			});
			context.waitTicks(100);
			picture(context, "growth-village");

			int town = game.getServer().computeOnServer(server -> GrowthScenes.untilWalled(player(server).level()));
			game.getServer().runOnServer(server -> GrowthScenes.lookAt(player(server), town, 40, 70, 45));
			waitFor(context, game, 2400, level -> GrowthScenes.isWalled(level, town), "the wall is not begun");
			context.waitTicks(100);
			game.getServer().runOnServer(server -> {
				GrowthScenes.hurry(player(server).level(), town, 1_000_000);
				GrowthScenes.lookAt(player(server), town, 30, 95, 50);
				System.out.println("Town: " + GrowthScenes.state(player(server).level(), town));
			});
			context.waitTicks(200);
			picture(context, "growth-wall");
			game.getServer().runOnServer(server -> GrowthScenes.lookAtGate(player(server), town, 16, 4));
			context.waitTicks(60);
			picture(context, "growth-gate");

			game.getServer().runOnServer(server -> {
				GrowthScenes.lookAt(player(server), village, 18, 22, 12);
				GrowthScenes.pass(player(server).level(), 24);
			});
			context.waitTicks(1300);
			game.getServer().runOnServer(server -> GrowthScenes.lookAt(player(server), town, -45, 60, 40));
			context.waitTicks(100);
			picture(context, "growth-return");
			game.getServer().runOnServer(server -> System.out.println("Town later: " + GrowthScenes.state(player(server).level(), town)));
		}
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, int ticks, Predicate<ServerLevel> condition, String problem) {
		for (int waited = 0; waited < ticks; waited += 10) {
			if (game.getServer().computeOnServer(server -> condition.test(player(server).level()))) return;
			context.waitTicks(10);
		}
		picture(context, "growth-problem");
		throw new IllegalStateException(problem);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
