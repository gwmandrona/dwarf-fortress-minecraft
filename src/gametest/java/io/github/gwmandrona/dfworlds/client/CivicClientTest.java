package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.civic.CivicScenes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Listens to a performer, stands trial and hears a ruler's demand in a real client, and takes pictures. */
public class CivicClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "difficulty peaceful",
				"gamerule advance_time false", "gamerule spawn_mobs false", "give @p dfworlds:silver_coin 30"}) {
				game.getServer().runCommand(command);
			}
			// The first day on which this ruler wants something, a little after the taverns open.
			int day = 0;
			game.getServer().runOnServer(server -> CivicScenes.waitOutside(player(server)));
			context.waitTicks(100);
			while (!game.getServer().computeOnServer(server -> CivicScenes.rulerWants(player(server)))) {
				check(++day < 60, "the ruler never wants anything");
				game.getServer().runCommand("time set " + (day * 24_000 + 12_000));
				context.waitTicks(2);
			}
			game.getServer().runCommand("time set " + (day * 24_000 + 12_000));
			waitFor(context, () -> game.getServer().computeOnServer(server -> CivicScenes.hasPerformer(player(server))), "nobody performs here");
			game.getServer().runOnServer(server -> CivicScenes.enterTavern(player(server)));
			context.waitTicks(330);
			picture(context, "civic-performance");
			game.getServer().runOnServer(server -> CivicScenes.bringPerformer(player(server)));
			context.waitTicks(10);
			game.getServer().runOnServer(server -> CivicScenes.talkToPerformer(player(server)));
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(5);
			picture(context, "civic-performer");
			context.getInput().pressKey(InputConstants.KEY_2);
			context.waitTicks(10);
			picture(context, "civic-tale");
			close(context);

			talkToRuler(context, game);
			picture(context, "civic-ruler");
			pick(context, "civic.demand");
			picture(context, "civic-demand");
			pick(context, "civic.promise");
			check(game.getServer().computeOnServer(server -> CivicScenes.promises(player(server))) == 1, "nothing was promised");
			close(context);

			game.getServer().runOnServer(server -> CivicScenes.accuse(player(server)));
			talkToRuler(context, game);
			// Two things to talk about by now, the demand and the trial.
			pick(context, "civic.matters");
			picture(context, "civic-matters");
			pick(context, "civic.trial");
			picture(context, "civic-trial");
			pick(context, "civic.admit");
			picture(context, "civic-sentence");
			pick(context, "civic.cells");
			context.waitTicks(60);
			picture(context, "civic-released");
			check(!game.getServer().computeOnServer(server -> CivicScenes.isWanted(player(server))), "still wanted");
		}
	}

	private static void talkToRuler(ClientGameTestContext context, TestSingleplayerContext game) {
		game.getServer().runOnServer(server -> CivicScenes.bringRuler(player(server)));
		context.waitTicks(10);
		game.getServer().runOnServer(server -> CivicScenes.talkToRuler(player(server)));
		context.waitForScreen(TalkScreen.class);
		context.waitTicks(5);
	}

	private interface Condition {
		boolean holds();
	}

	private static void waitFor(ClientGameTestContext context, Condition condition, String otherwise) {
		for (int i = 0; !condition.holds(); i++) {
			check(i < 60, otherwise);
			context.waitTicks(10);
		}
	}

	/** Answers with the reply that has this id. */
	private static void pick(ClientGameTestContext context, String id) {
		context.runOnClient(client -> check(client.gui.screen() instanceof TalkScreen talk && talk.choose(id), "cannot say " + id));
		context.waitTicks(10);
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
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
