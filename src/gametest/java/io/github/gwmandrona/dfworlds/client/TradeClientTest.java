package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.civic.TradeScenes;
import io.github.gwmandrona.dfworlds.story.BuildingScenes;
import io.github.gwmandrona.dfworlds.trade.Stall;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Looks at the trading halls of every people in a real client, then buys and sells in one, and takes pictures. */
public class TradeClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> {
			client.getWindow().setWindowed(1920, 1080);
			client.options.renderDistance().set(12);
		});
		lookAtHalls(context);
		trade(context);
	}

	private static void lookAtHalls(ClientGameTestContext context) {
		context.runOnClient(client -> client.gui.hud.toggle());
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(true).adjustSettings(settings -> {
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			for (String command : new String[] {"gamerule send_command_feedback false", "time set 3500", "gamerule advance_time false", "gamerule spawn_mobs false"}) {
				game.getServer().runCommand(command);
			}
			List<BuildingScenes.View> views = game.getServer().computeOnServer(server -> BuildingScenes.halls(server.overworld()));
			for (BuildingScenes.View view : views) {
				game.getServer().runOnServer(server -> {
					ServerPlayer player = player(server);
					player.getAbilities().flying = true;
					player.onUpdateAbilities();
					player.teleportTo(player.level(), view.x(), view.y(), view.z(), Set.of(), view.yaw(), view.pitch(), true);
				});
				context.waitTicks(view.ticks());
				picture(context, "hall-" + view.name());
			}
		}
		context.runOnClient(client -> client.gui.hud.toggle());
	}

	private static void trade(ClientGameTestContext context) {
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "difficulty peaceful",
				"gamerule advance_time false", "gamerule spawn_mobs false", "time set 6000", "df coins 2374"}) {
				game.getServer().runCommand(command.startsWith("df") ? "execute as @p run " + command : command);
			}
			game.getServer().runOnServer(server -> TradeScenes.arrive(player(server)));
			context.waitTicks(100);
			picture(context, "trade-outside");
			game.getServer().runOnServer(server -> TradeScenes.enter(player(server)));
			for (int i = 0; game.getServer().computeOnServer(server -> TradeScenes.traders(player(server))) < 7; i++) {
				check(i < 60, "not everybody came to work");
				context.waitTicks(10);
			}
			context.waitTicks(120);
			picture(context, "trade-inside");
			game.getServer().runOnServer(server -> TradeScenes.fillPack(player(server)));
			game.getServer().runOnServer(server -> TradeScenes.visit(player(server), Stall.ARMS));
			// Until Minecraft has congratulated them on everything they carry.
			context.waitTicks(200);
			picture(context, "trade-stall");
			game.getServer().runOnServer(server -> TradeScenes.talk(player(server), Stall.ARMS));
			context.waitForScreen(TradeScreen.class);
			for (Stall stall : Stall.ALL) {
				context.runOnClient(client -> screen(client).openForTest(false, stall));
				context.runOnClient(client -> screen(client).pickForTest());
				context.waitTicks(3);
				picture(context, "trade-" + stall.name().toLowerCase(java.util.Locale.ROOT));
			}
			context.runOnClient(client -> screen(client).openForTest(true, null));
			context.runOnClient(client -> screen(client).pickForTest());
			context.waitTicks(3);
			picture(context, "trade-sell");
			context.runOnClient(client -> screen(client).openForTest(false, null));
			context.runOnClient(client -> screen(client).pickForTest());
			context.waitTicks(3);
			picture(context, "trade-notices");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);

			game.getServer().runOnServer(server -> TradeScenes.visitBoard(player(server)));
			context.waitTicks(60);
			picture(context, "trade-board");
			check(game.getServer().computeOnServer(server -> TradeScenes.readBoard(player(server))), "nobody can read the board");
			context.waitForScreen(TradeScreen.class);
			check(context.computeOnClient(client -> screen(client).shownForTest().goods().isEmpty()), "the board sells something");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);
		}
	}

	private static TradeScreen screen(net.minecraft.client.Minecraft client) {
		return (TradeScreen) client.gui.screen();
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
