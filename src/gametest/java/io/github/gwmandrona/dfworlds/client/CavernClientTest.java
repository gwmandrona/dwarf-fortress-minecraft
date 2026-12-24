package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.cavern.CavernBeast;
import io.github.gwmandrona.dfworlds.cavern.CavernScenes;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Visits a camp in each cavern in a real client, talks and trades there, and takes pictures. */
public class CavernClientTest implements FabricClientGameTest {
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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 6000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:cavern_creatures false"}) {
				game.getServer().runCommand(command);
			}
			for (int layer = 0; layer < 3; layer++) {
				int here = layer;
				onServer(game, player -> CavernScenes.toCamp(player, here));
				waitUntilSettled(context, game);
				context.waitTicks(80);
				picture(context, "caverns-camp-" + (layer + 1));
				if (layer == 0) {
					onServer(game, player -> CavernScenes.talk(player, 0));
					context.waitForScreen(TalkScreen.class);
					context.waitTicks(10);
					picture(context, "caverns-gesture");
					onServer(game, player -> CavernScenes.talk(player, 45));
					context.waitTicks(10);
					picture(context, "caverns-talk");
					onServer(game, player -> CavernScenes.ask(player, "tribe.trade"));
					context.waitForScreen(MerchantScreen.class);
					context.waitTicks(10);
					picture(context, "caverns-trade");
					context.setScreen(() -> null);
				}
				onServer(game, player -> CavernScenes.toGrowth(player, here));
				context.waitTicks(200);
				picture(context, "caverns-growth-" + (layer + 1));
			}
			onServer(game, CavernScenes::showPeoples);
			context.waitTicks(60);
			picture(context, "caverns-peoples");
			List<CavernBeast> beasts = List.of(CavernBeast.values());
			for (int half = 0; half < 2; half++) {
				List<CavernBeast> shown = beasts.subList(half * beasts.size() / 2, (half + 1) * beasts.size() / 2);
				onServer(game, player -> CavernScenes.showBeasts(player, shown));
				context.waitTicks(40);
				picture(context, "caverns-beasts-" + (half + 1));
			}
			onServer(game, CavernScenes::plantField);
			context.waitTicks(40);
			picture(context, "caverns-crops");
		}
	}

	private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void waitUntilSettled(ClientGameTestContext context, TestSingleplayerContext game) {
		for (int waited = 0; waited < 2400; waited += 10) {
			if (game.getServer().computeOnServer(server -> CavernScenes.isSettled(server.getPlayerList().getPlayers().getFirst()))) {
				return;
			}
			context.waitTicks(10);
		}
		throw new AssertionError("No tribe settled: " + game.getServer().computeOnServer(server -> CavernScenes.describe(server.getPlayerList().getPlayers().getFirst())));
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
