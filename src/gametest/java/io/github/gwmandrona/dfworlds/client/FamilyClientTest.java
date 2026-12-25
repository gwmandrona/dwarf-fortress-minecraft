package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.story.FamilyScenes;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Meets a family of smiths and the child of a ruler in a real client, before and after they grow up, and takes pictures. */
public class FamilyClientTest implements FabricClientGameTest {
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
			game.getServer().runOnServer(server -> {
				FamilyScenes.moveIn(player(server).level());
				FamilyScenes.arrive(player(server));
			});
			waitFor(context, game, player -> FamilyScenes.lookAt(player, FamilyScenes.DAUGHTER), "the daughter is not in the town");
			context.waitTicks(100);
			picture(context, "family-daughter-child");
			waitFor(context, game, player -> FamilyScenes.body(player.level(), FamilyScenes.ruler(player.level())) != null, "the ruler is not in the town");
			game.getServer().runOnServer(server -> {
				ServerPlayer player = player(server);
				FamilyScenes.befriend(player, FamilyScenes.DAUGHTER);
				FamilyScenes.die(player.level(), FamilyScenes.SMITH);
				FamilyScenes.slay(player, FamilyScenes.ruler(player.level()));
				FamilyScenes.befriend(player, FamilyScenes.DAUGHTER);
				FamilyScenes.pass(player.level(), 8);
			});
			waitFor(context, game, player -> FamilyScenes.body(player.level(), FamilyScenes.DAUGHTER) != null && !FamilyScenes.body(player.level(), FamilyScenes.DAUGHTER).isBaby(), "she never grew up");
			game.getServer().runOnServer(server -> {
				FamilyScenes.pardon(player(server));
				FamilyScenes.lookAt(player(server), FamilyScenes.DAUGHTER);
			});
			context.waitTicks(40);
			picture(context, "family-news");
			context.waitTicks(240);
			picture(context, "family-daughter-grown");
			game.getServer().runOnServer(server -> FamilyScenes.ask(player(server), FamilyScenes.DAUGHTER, ""));
			context.waitForScreen(TalkScreen.class);
			game.getServer().runOnServer(server -> FamilyScenes.ask(player(server), FamilyScenes.DAUGHTER, "ties"));
			context.waitTicks(10);
			picture(context, "family-ties");
			close(context);
			game.getServer().runOnServer(server -> FamilyScenes.lookAt(player(server), FamilyScenes.HEIR));
			context.waitTicks(20);
			game.getServer().runOnServer(server -> FamilyScenes.ask(player(server), FamilyScenes.HEIR, ""));
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(5);
			picture(context, "family-heir");
			close(context);
			game.getServer().runOnServer(server -> FamilyScenes.lookAt(player(server), FamilyScenes.DAUGHTER));
			context.waitTicks(10);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			InterfaceClientTest.openTab(context, JournalScreen.Tab.RELATIONSHIPS);
			context.waitTicks(5);
			picture(context, "family-page");
			// The button at the bottom of the right page.
			click(context, Look.WIDTH - 45, Look.HEIGHT - 24);
			picture(context, "family-tree");
			close(context);
		}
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
		picture(context, "family-problem");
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
