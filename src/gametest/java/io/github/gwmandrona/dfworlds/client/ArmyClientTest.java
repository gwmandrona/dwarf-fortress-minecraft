package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.story.ArmyScenes;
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

/** Meets an army on a real road, joins it, sees its camp and a battle, and takes pictures. */
public class ArmyClientTest implements FabricClientGameTest {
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
			game.getServer().runOnServer(server -> ArmyScenes.onTheRoad(player(server), false));
			waitFor(context, game, 600, level -> ArmyScenes.captain(level) != null, "nobody comes");
			double begun = ArmyScenes.travelled();
			for (int i = 1; i <= 3; i++) {
				context.waitTicks(180);
				game.getServer().runOnServer(server -> ArmyScenes.watch(player(server), 10, 6, 2.5));
				System.out.println("Army after " + i * 9 + " s: " + (ArmyScenes.travelled() - begun) + " blocks");
				context.waitTicks(20);
				picture(context, "army-road-" + i);
			}
			if (ArmyScenes.travelled() - begun < 25) throw new IllegalStateException("They came only " + (ArmyScenes.travelled() - begun) + " blocks far");

			game.getServer().runOnServer(server -> ArmyScenes.watch(player(server), 3, 0, 0));
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(10);
			picture(context, "army-talk");
			InterfaceClientTest.reply(context, "army.why");
			context.waitTicks(10);
			picture(context, "army-why");
			InterfaceClientTest.reply(context, "army.join");
			context.waitTicks(10);
			InterfaceClientTest.reply(context, "army.swear");
			context.waitTicks(10);
			picture(context, "army-sworn");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			InterfaceClientTest.openTab(context, JournalScreen.Tab.PROMISES);
			context.waitTicks(10);
			picture(context, "army-journal");
			InterfaceClientTest.openTab(context, JournalScreen.Tab.MAP);
			context.waitTicks(10);
			picture(context, "army-map");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);

			game.getServer().runOnServer(server -> ArmyScenes.camp(player(server).level()));
			waitFor(context, game, 600, level -> ArmyScenes.captain(level) != null && ArmyScenes.hasCamp(level), "they have no camp");
			context.waitTicks(160);
			game.getServer().runOnServer(server -> ArmyScenes.watch(player(server), 14, 10, 6));
			context.waitTicks(40);
			picture(context, "army-camp");

			game.getServer().runOnServer(server -> ArmyScenes.onTheRoad(player(server), true));
			waitFor(context, game, 1200, ArmyScenes::isInBattle, "nobody fights");
			for (int i = 1; i <= 3; i++) {
				context.waitTicks(30);
				game.getServer().runOnServer(server -> ArmyScenes.watch(player(server), 11, 9, 4));
				context.waitTicks(20);
				picture(context, "army-battle-" + i);
			}
			waitFor(context, game, 6000, level -> !ArmyScenes.isInBattle(level), "the battle goes on");
			context.waitTicks(40);
			picture(context, "army-victory");
		}
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, int ticks, Predicate<ServerLevel> condition, String problem) {
		for (int waited = 0; waited < ticks; waited += 10) {
			if (game.getServer().computeOnServer(server -> condition.test(player(server).level()))) return;
			context.waitTicks(10);
		}
		picture(context, "army-problem");
		throw new IllegalStateException(problem);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
