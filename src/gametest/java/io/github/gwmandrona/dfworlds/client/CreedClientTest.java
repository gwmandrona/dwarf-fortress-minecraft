package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.story.CreedScenes;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Listens to a prophet, wins a town and watches a cult in a real client, and takes pictures of all of it. */
public class CreedClientTest implements FabricClientGameTest {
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
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false", "gamerule dfworlds:festivals false", "gamerule dfworlds:faiths true", "gamerule dfworlds:cults true"}) {
				game.getServer().runCommand(command);
			}
			game.getServer().runOnServer(server -> CreedScenes.arrive(player(server), CreedScenes.TOWN));
			pause(context, 100);
			game.getServer().runOnServer(server -> CreedScenes.prophet(player(server)));
			waitFor(context, game, CreedScenes::isHeard, "nobody listens to the prophet");
			game.getServer().runOnServer(server -> CreedScenes.listen(player(server)));
			pause(context, 150);
			picture(context, "faith-sermon");
			game.getServer().runOnServer(server -> CreedScenes.speak(player(server), ""));
			context.waitForScreen(TalkScreen.class);
			for (String step : new String[] {"greeting", "ask", "road", "take"}) {
				if (!step.equals("greeting")) game.getServer().runOnServer(server -> CreedScenes.speak(player(server), step));
				context.waitTicks(10);
				picture(context, "faith-talk-" + step);
			}
			close(context);
			openFaith(context, true);
			picture(context, "faith-page");
			close(context);
			game.getServer().runOnServer(server -> {
				CreedScenes.convert(player(server));
				CreedScenes.temple(player(server));
			});
			context.waitTicks(40);
			picture(context, "faith-temple");
			openFaith(context, false);
			picture(context, "faith-page-later");
			click(context, Look.WIDTH - 80, Look.HEIGHT - 20);
			context.waitTicks(20);
			picture(context, "faith-map");
			close(context);

			game.getServer().runCommand("time set 16000");
			game.getServer().runOnServer(server -> CreedScenes.arrive(player(server), CreedScenes.FEARFUL));
			pause(context, 100);
			game.getServer().runOnServer(server -> CreedScenes.cult(player(server)));
			waitFor(context, game, CreedScenes::isMeeting, "no cult meets");
			game.getServer().runOnServer(server -> CreedScenes.watch(player(server)));
			context.waitTicks(40);
			picture(context, "faith-rite");
		}
	}

	/** @param shown whether to take a picture of the first page */
	private static void openFaith(ClientGameTestContext context, boolean shown) {
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitForScreen(JournalScreen.class);
		InterfaceClientTest.openTab(context, JournalScreen.Tab.CHARACTER);
		context.waitTicks(5);
		if (shown) picture(context, "faith-you");
		// The lower right one of the four buttons on the right page.
		click(context, Look.WIDTH - 45, Look.HEIGHT - 20);
		context.waitTicks(10);
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	/** While nothing is to be seen, a small window saves most of the drawing, which takes longest where there is no graphics card. */
	private static void size(ClientGameTestContext context, boolean large) {
		context.runOnClient(client -> client.getWindow().setWindowed(large ? 1920 : 320, large ? 1080 : 180));
		context.waitTicks(3);
	}

	private static void pause(ClientGameTestContext context, int ticks) {
		size(context, false);
		context.waitTicks(ticks);
		size(context, true);
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, Predicate<ServerPlayer> condition, String problem) {
		size(context, false);
		for (int waited = 0; waited < 2400; waited += 10) {
			if (game.getServer().computeOnServer(server -> condition.test(player(server)))) {
				size(context, true);
				return;
			}
			context.waitTicks(10);
		}
		size(context, true);
		picture(context, "faith-problem");
		throw new IllegalStateException(problem + ": " + game.getServer().computeOnServer(server -> CreedScenes.problem(player(server))));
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
