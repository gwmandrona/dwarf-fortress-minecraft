package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.story.ReignScenes;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Rises from a stranger to the throne in a real client, and takes pictures of the page about it. */
public class ReignClientTest implements FabricClientGameTest {
	private static final int SCALE = 4;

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
			game.getServer().runOnServer(server -> ReignScenes.arrive(player(server)));
			waitFor(context, game, ReignScenes::meetRuler, "the ruler is not in the town");
			openRealm(context);
			picture(context, "realm-beginning");
			close(context);
			game.getServer().runOnServer(server -> ReignScenes.speak(player(server), ""));
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(10);
			picture(context, "realm-ruler");
			for (String[] step : new String[][] {{"ask", "swear"}, {"swear", "service"}}) {
				game.getServer().runOnServer(server -> ReignScenes.speak(player(server), step[0]));
				context.waitTicks(10);
				picture(context, "realm-" + step[1]);
			}
			close(context);
			game.getServer().runOnServer(server -> ReignScenes.raise(player(server), false));
			openRealm(context);
			picture(context, "realm-lord");
			close(context);
			game.getServer().runOnServer(server -> {
				ReignScenes.raise(player(server), true);
				ReignScenes.rule(player(server));
			});
			openRealm(context);
			picture(context, "realm-ruler-page");
			context.getInput().setCursorPos(1920 / 2 - 200, 1080 / 2);
			context.waitTicks(2);
			for (int i = 0; i < 8; i++) context.getInput().scroll(-1);
			context.waitTicks(5);
			picture(context, "realm-ruler-page-down");
			close(context);
			context.waitTicks(20);
			picture(context, "realm-screen");
		}
	}

	private static void openRealm(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitForScreen(JournalScreen.class);
		InterfaceClientTest.openTab(context, JournalScreen.Tab.CHARACTER);
		context.waitTicks(5);
		// The middle one of the three buttons at the bottom of the right page.
		click(context, Look.WIDTH * 3 / 4, Look.HEIGHT - 24);
		context.waitTicks(10);
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, Predicate<ServerPlayer> condition, String problem) {
		for (int waited = 0; waited < 2400; waited += 10) {
			if (game.getServer().computeOnServer(server -> condition.test(player(server)))) return;
			context.waitTicks(10);
		}
		picture(context, "realm-problem");
		throw new IllegalStateException(problem);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void click(ClientGameTestContext context, int x, int y) {
		int left = (1920 / SCALE - Look.WIDTH) / 2, top = (1080 / SCALE - Look.HEIGHT - Look.TAB + 4) / 2 + Look.TAB - 4;
		context.getInput().setCursorPos((left + x) * SCALE, (top + y) * SCALE);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(5);
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
