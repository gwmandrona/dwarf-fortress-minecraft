package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.story.CaravanScenes;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Meets a caravan on a real road, promises to guard it, sees it attacked, follows it to town, and takes pictures. */
public class CaravanClientTest implements FabricClientGameTest {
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
				"gamerule advance_time false", "gamerule spawn_mobs false"}) {
				game.getServer().runCommand(command);
			}
			game.getServer().runOnServer(server -> CaravanScenes.onTheRoad(player(server), 1));
			waitFor(context, game, 600, level -> CaravanScenes.trader(level) != null, "nobody comes");
			double begun = CaravanScenes.travelled();
			for (int i = 1; i <= 4; i++) {
				context.waitTicks(200);
				game.getServer().runOnServer(server -> CaravanScenes.watch(player(server), 9, 6, 2));
				System.out.println("Caravan after " + i * 10 + " s: " + (CaravanScenes.travelled() - begun) + " blocks");
				context.waitTicks(20);
				picture(context, "caravan-road-" + i);
			}
			if (CaravanScenes.travelled() - begun < 40) throw new IllegalStateException("They came only " + (CaravanScenes.travelled() - begun) + " blocks far");

			game.getServer().runOnServer(server -> CaravanScenes.watch(player(server), 3, 0, 0));
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(10);
			picture(context, "caravan-talk");
			InterfaceClientTest.reply(context, "caravan.work");
			context.waitTicks(10);
			picture(context, "caravan-work");
			InterfaceClientTest.reply(context, "caravan.guard");
			context.waitTicks(10);
			InterfaceClientTest.reply(context, "caravan.trade");
			context.waitForScreen(MerchantScreen.class);
			context.waitTicks(10);
			picture(context, "caravan-trade");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			InterfaceClientTest.openTab(context, JournalScreen.Tab.PROMISES);
			context.waitTicks(10);
			picture(context, "caravan-journal");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);

			game.getServer().runOnServer(server -> CaravanScenes.ambush(player(server).level()));
			waitFor(context, game, 600, CaravanScenes::isFighting, "nobody attacks");
			game.getServer().runOnServer(server -> CaravanScenes.watch(player(server), 12, 8, 3));
			context.waitTicks(40);
			picture(context, "caravan-attack");
			game.getServer().runOnServer(server -> CaravanScenes.foes(player(server).level()).forEach(foe -> foe.kill(player(server).level())));
			waitFor(context, game, 600, level -> !CaravanScenes.isFighting(level), "the fight goes on");

			game.getServer().runOnServer(server -> CaravanScenes.nearTown(player(server)));
			waitFor(context, game, 2400, level -> CaravanScenes.isInMarket() && CaravanScenes.trader(level) != null, "they do not get to town");
			context.waitTicks(200);
			game.getServer().runOnServer(server -> CaravanScenes.watch(player(server), 8, 5, 2));
			context.waitTicks(20);
			picture(context, "caravan-market");
		}
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, int ticks, Predicate<ServerLevel> condition, String problem) {
		for (int waited = 0; waited < ticks; waited += 10) {
			if (game.getServer().computeOnServer(server -> condition.test(player(server).level()))) return;
			context.waitTicks(10);
		}
		picture(context, "caravan-problem");
		throw new IllegalStateException(problem);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
