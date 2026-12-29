package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.civic.TradeScenes;
import io.github.gwmandrona.dfworlds.job.JobScenes;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Finds work in a town in a real client, waits on guests, catches an outlaw, and takes pictures. */
public class JobClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> {
			client.getWindow().setWindowed(1920, 1080);
			client.options.renderDistance().set(10);
		});
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false",
				"gamerule advance_time false", "gamerule spawn_mobs false", "time set 6000"}) {
				game.getServer().runCommand(command);
			}
			game.getServer().runCommand("effect give @p minecraft:resistance infinite 4 true");
			on(game, JobScenes::arrive);
			context.waitTicks(200);

			// The board, and somebody who looks for help.
			on(game, TradeScenes::visitBoard);
			context.waitTicks(60);
			check(ask(game, TradeScenes::readBoard), "nobody can read the board");
			context.waitForScreen(TradeScreen.class);
			String job = ask(game, JobScenes::openings).getFirst();
			int notice = context.computeOnClient(client -> {
				var notices = ((TradeScreen) client.gui.screen()).shownForTest().notices();
				return (int) notices.stream().takeWhile(n -> !n.id().equals("job:hire " + job)).count();
			});
			context.runOnClient(client -> ((TradeScreen) client.gui.screen()).pickForTest(notice));
			context.waitTicks(3);
			picture(context, "jobs-board");
			close(context);
			on(game, JobScenes::arrive);
			UUID boss = wait(context, game, player -> JobScenes.boss(player, job), "the employer is not in town");
			talk(context, game, boss);
			picture(context, "jobs-employer");
			InterfaceClientTest.reply(context, "job");
			context.waitTicks(10);
			picture(context, "jobs-offer");
			InterfaceClientTest.reply(context, "job:" + job + ":hire");
			context.waitTicks(10);
			picture(context, "jobs-tasks");
			context.getInput().pressKey(InputConstants.KEY_1);
			context.waitTicks(10);
			picture(context, "jobs-task");
			context.getInput().pressKey(InputConstants.KEY_1);
			context.waitTicks(10);
			check(ask(game, JobScenes::tasks) == 1, "the task was not taken");
			close(context);

			// The journal.
			on(game, player -> JobScenes.give(player, "INNKEEPER", "SERVE"));
			on(game, JobScenes::remember);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			context.waitTicks(5);
			picture(context, "jobs-journal");
			// Between "Skills" and "Legend".
			LegendClientTest.click(context, 232, 163);
			context.waitTicks(10);
			picture(context, "jobs-page");
			close(context);

			on(game, JobScenes::enterTavern);
			UUID guest = wait(context, game, JobScenes::guest, "nobody comes to the tavern");
			context.waitTicks(60);
			picture(context, "jobs-tavern");
			talk(context, game, guest);
			picture(context, "jobs-guest");
			context.getInput().pressKey(InputConstants.KEY_1);
			context.waitTicks(10);
			picture(context, "jobs-served");
			close(context);

			// An outlaw, who is brought back alive.
			on(game, player -> JobScenes.give(player, "BOUNTY_HUNTER", "WANTED"));
			on(game, player -> player.getInventory().clearContent());
			game.getServer().runCommand("execute as @p run df job innkeeper 0");
			on(game, JobScenes::dropTavern);
			on(game, player -> JobScenes.goToWork(player, 9));
			UUID outlaw = wait(context, game, JobScenes::outlaw, "there is no outlaw");
			context.waitTicks(20);
			picture(context, "jobs-outlaw");
			on(game, JobScenes::beat);
			context.waitTicks(5);
			game.getServer().runOnServer(server -> MoodClientTest.face(server, outlaw));
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(60);
			picture(context, "jobs-prisoner");
			check(ask(game, JobScenes::isBound), "the outlaw is not bound");
		}
	}

	private static <T> T wait(ClientGameTestContext context, TestSingleplayerContext game, Function<ServerPlayer, T> what, String problem) {
		for (int waited = 0; waited < 1200; waited += 10) {
			T found = ask(game, what);
			if (found != null) {
				return found;
			}
			context.waitTicks(10);
		}
		picture(context, "jobs-problem");
		throw new IllegalStateException(problem);
	}

	private static void talk(ClientGameTestContext context, TestSingleplayerContext game, UUID who) {
		game.getServer().runOnServer(server -> MoodClientTest.face(server, who));
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(TalkScreen.class);
		context.waitTicks(3);
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	private static void on(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
	}

	private static <T> T ask(TestSingleplayerContext game, Function<ServerPlayer, T> question) {
		return game.getServer().computeOnServer(server -> question.apply(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
