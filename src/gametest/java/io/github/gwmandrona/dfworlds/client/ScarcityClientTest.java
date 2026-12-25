package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.story.ScarcityScenes;
import io.github.gwmandrona.dfworlds.story.SmithScenes;
import java.util.UUID;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Comes to a hungry town in a real client, feeds it, and takes pictures. */
public class ScarcityClientTest implements FabricClientGameTest {
	/** The town that {@link MoodClientTest#visit} goes to. */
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
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false", "gamerule dfworlds:strange_moods false", "gamerule dfworlds:shortages true"}) {
				game.getServer().runCommand(command);
			}
			onServer(game, player -> ScarcityScenes.runShort(player, TOWN, "FOOD"));
			game.getServer().runOnServer(MoodClientTest::visit);
			context.waitTicks(30);
			picture(context, "shortage-arrival");
			context.waitTicks(200);
			onServer(game, player -> ScarcityScenes.lookAtSquare(player, TOWN));
			context.waitTicks(40);
			picture(context, "shortage-food-square");
			onServer(game, ScarcityScenes::pack);
			UUID someone = game.getServer().computeOnServer(server -> ScarcityScenes.someone(server.getPlayerList().getPlayers().getFirst(), TOWN));
			talk(context, game, someone);
			picture(context, "shortage-talk");
			for (String[] step : new String[][] {{"want.ask", "shortage-why"}, {"want.pledge", "shortage-promise"}, {"want.ask", ""}, {"want.give", "shortage-give"}, {"want.give_now", "shortage-thanks"}}) {
				InterfaceClientTest.reply(context, step[0].equals("want.give_now") ? "want.give_now:" + game.getServer().computeOnServer(server -> ScarcityScenes.left(server.getPlayerList().getPlayers().getFirst(), TOWN)) : step[0]);
				context.waitTicks(10);
				if (!step[1].isEmpty()) picture(context, step[1]);
			}
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(120);
			onServer(game, player -> {
				ScarcityScenes.runShort(player, TOWN, "METAL");
				ScarcityScenes.lookAtSquare(player, TOWN);
			});
			context.waitTicks(130);
			picture(context, "shortage-metal-square");
			UUID keeper = game.getServer().computeOnServer(server -> SmithScenes.weaponsmith(server.getPlayerList().getPlayers().getFirst()));
			context.waitTicks(5);
			game.getServer().runOnServer(server -> MoodClientTest.face(server, keeper));
			context.waitTicks(10);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(MerchantScreen.class);
			context.waitTicks(5);
			picture(context, "shortage-prices");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			onServer(game, player -> ScarcityScenes.plenty(player, TOWN));
			context.waitTicks(130);
			onServer(game, player -> ScarcityScenes.lookAtSquare(player, TOWN));
			context.waitTicks(20);
			picture(context, "shortage-plenty-square");
		}
	}

	private static void talk(ClientGameTestContext context, TestSingleplayerContext game, UUID who) {
		game.getServer().runOnServer(server -> MoodClientTest.face(server, who));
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
