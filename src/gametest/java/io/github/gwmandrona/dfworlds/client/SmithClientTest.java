package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.story.SmithScenes;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Looks at the new metals in a real client, has something made, and takes pictures. */
public class SmithClientTest implements FabricClientGameTest {
	/** A town above ground in the sample world, the same as for the moods. */
	private static final int TOWN = 6;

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
			onServer(game, SmithScenes::showRoom);
			context.waitTicks(60);
			picture(context, "metals-gear");
			onServer(game, SmithScenes::fillBags);
			game.getServer().runCommand("gamemode survival @p");
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitForScreen(InventoryScreen.class);
			// Over the masterwork, the sixth in the first row.
			double[] at = context.computeOnClient(client -> new double[] {(client.gui.screen().width - 176) / 2 + 16 + 5 * 18, (client.gui.screen().height - 166) / 2 + 92,
				client.getWindow().getGuiScale()});
			context.getInput().setCursorPos(at[0] * at[2], at[1] * at[2]);
			context.waitTicks(5);
			picture(context, "metals-quality");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			game.getServer().runCommand("gamemode creative @p");

			game.getServer().runOnServer(MoodClientTest::visit);
			context.waitTicks(200);
			onServer(game, SmithScenes::payFor);
			UUID smith = game.getServer().computeOnServer(server -> SmithScenes.smith(server.getPlayerList().getPlayers().getFirst(), TOWN));
			talk(context, game, smith);
			picture(context, "metals-smith");
			InterfaceClientTest.reply(context, "forge");
			context.waitTicks(10);
			picture(context, "metals-order-arms");
			InterfaceClientTest.reply(context, "forge:weapons");
			context.waitTicks(10);
			picture(context, "metals-order-weapons");
			InterfaceClientTest.reply(context, "forge:SWORD");
			context.waitTicks(10);
			picture(context, "metals-order-metals");
			InterfaceClientTest.reply(context, "forge:SWORD:BRONZE");
			context.waitTicks(10);
			picture(context, "metals-order-taken");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(5);
			game.getServer().runOnServer(server -> SmithScenes.hurry(server.getPlayerList().getPlayers().getFirst().level()));
			context.waitTicks(40);
			talk(context, game, smith);
			picture(context, "metals-order-ready");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(5);
			UUID keeper = game.getServer().computeOnServer(server -> SmithScenes.weaponsmith(server.getPlayerList().getPlayers().getFirst()));
			context.waitTicks(5);
			game.getServer().runOnServer(server -> MoodClientTest.face(server, keeper));
			context.waitTicks(10);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(MerchantScreen.class);
			context.waitTicks(5);
			picture(context, "metals-shop");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		}
	}

	private static void talk(ClientGameTestContext context, TestSingleplayerContext game, UUID smith) {
		game.getServer().runOnServer(server -> MoodClientTest.face(server, smith));
		context.waitTicks(5);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(TalkScreen.class);
		context.waitTicks(3);
	}

	private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
