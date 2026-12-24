package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.underworld.UnderworldScenes;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Opens the underworld in a real client, falls in, climbs out again, and takes pictures. */
public class UnderworldClientTest implements FabricClientGameTest {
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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 1000",
				"gamerule advance_time false", "gamerule spawn_mobs false"}) {
				game.getServer().runCommand(command);
			}
			onServer(game, UnderworldScenes::besideSpire);
			context.waitTicks(200);
			picture(context, "underworld-spire");
			onServer(game, UnderworldScenes::digToTheRoot);
			context.waitTicks(100);
			picture(context, "underworld-warning");
			onServer(game, UnderworldScenes::digThrough);
			context.waitTicks(180);
			picture(context, "underworld-open");

			// Off the ledge, in survival, without wings.
			onServer(game, UnderworldScenes::stepOff);
			waitFor(context, game, 600, UnderworldScenes::isBelow, "the player does not fall into the underworld");
			waitFor(context, game, 1200, player -> player.onGround(), "the player never lands");
			if (game.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().getHealth()) < 20) {
				throw new AssertionError("the fall hurt");
			}
			context.waitTicks(60);
			picture(context, "underworld-landing");
			onServer(game, UnderworldScenes::overlook);
			context.waitTicks(200);
			picture(context, "underworld-view");
			onServer(game, UnderworldScenes::beforeKeep);
			context.waitTicks(100);
			picture(context, "underworld-keep");
			onServer(game, UnderworldScenes::callLord);
			context.waitTicks(25);
			picture(context, "underworld-lord");

			// All the way up the ladder.
			onServer(game, UnderworldScenes::toLadder);
			context.waitTicks(20);
			context.getInput().holdKey(options -> options.keyUp);
			waitFor(context, game, 2400, player -> !UnderworldScenes.isBelow(player), "the ladder does not lead out");
			waitFor(context, game, 1200, player -> player.getY() > -215, "the ladder stops halfway");
			context.getInput().releaseKey(options -> options.keyUp);

			game.getServer().runCommand("time set 18000");
			onServer(game, UnderworldScenes::atSurface);
			context.waitTicks(200);
			onServer(game, UnderworldScenes::hunt);
			context.waitTicks(60);
			picture(context, "underworld-hunt");
			if (!game.getServer().computeOnServer(server -> UnderworldScenes.isHunted(server.getPlayerList().getPlayers().getFirst()))) {
				throw new AssertionError("no demons came up");
			}
		}
	}

	private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, int ticks, Predicate<ServerPlayer> condition, String problem) {
		for (int waited = 0; waited < ticks; waited += 10) {
			if (game.getServer().computeOnServer(server -> condition.test(server.getPlayerList().getPlayers().getFirst()))) {
				return;
			}
			context.waitTicks(10);
		}
		throw new AssertionError(problem);
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
