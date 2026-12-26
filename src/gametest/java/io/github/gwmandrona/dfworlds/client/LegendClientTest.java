package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.embark.EmbarkPayloads;
import io.github.gwmandrona.dfworlds.embark.Loadout;
import io.github.gwmandrona.dfworlds.story.LegendScenes;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

/** Leads three lives in one world, in a real client, and takes pictures of what is left of each. */
public class LegendClientTest implements FabricClientGameTest {
	/** Goldenwood, a human town. */
	private static final int HOME = 6;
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
			context.waitForScreen(EmbarkScreen.class);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 2000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false"}) {
				game.getServer().runCommand(command);
			}
			context.waitTicks(60);
			click(context, 80, 184);
			click(context, 110, 184);
			context.getInput().pressKey(InputConstants.KEY_END);
			for (int i = 0; i < 20; i++) context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
			context.getInput().typeChars("Rimtar Ashbeard");
			context.waitTicks(2);
			picture(context, "legend-name");
			context.runOnClient(client -> ((EmbarkScreen) client.gui.screen()).startIn(HOME));
			click(context, 230, 184);
			arrive(context);
			check(game, player -> LegendScenes.nameOf(player).equals("Rimtar Ashbeard"), "the name was not taken");
			game.getServer().runOnServer(server -> {
				player(server).getInventory().add(new net.minecraft.world.item.ItemStack(Items.DIAMOND_AXE));
				LegendScenes.becomeAHero(player(server));
			});
			waitFor(context, game, player -> LegendScenes.lookAt(player, false), "no statue stands in the town");
			// Until the news in the chat fades.
			context.waitTicks(240);
			picture(context, "legend-statue");
			openLegend(context);
			picture(context, "legend-page");
			click(context, 230, 184);
			picture(context, "legend-retire");
			click(context, 230, 184);
			context.waitForScreen(EmbarkScreen.class);
			context.waitTicks(10);
			picture(context, "legend-next");
			click(context, 80, 184);
			picture(context, "legend-next-name");
			context.runOnClient(client -> ((EmbarkScreen) client.gui.screen()).startIn(HOME));
			click(context, 230, 184);
			arrive(context);
			check(game, player -> !LegendScenes.nameOf(player).equals("Rimtar Ashbeard") && player.getInventory().countItem(Items.DIAMOND_AXE) == 0, "the next one is the last one");
			waitFor(context, game, LegendScenes::lookAtLast, "the last one is not in the town");
			context.waitTicks(240);
			picture(context, "legend-last");
			check(game, player -> !LegendScenes.askForThings(player).isEmpty() && player.getInventory().countItem(Items.DIAMOND_AXE) == 1, "the axe is gone");
			openLegend(context);
			picture(context, "legend-page-next");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);

			game.getServer().runCommand("gamerule dfworlds:final_death true");
			game.getServer().runOnServer(server -> player(server).kill(player(server).level()));
			context.waitTicks(40);
			picture(context, "legend-death");
			context.runOnClient(client -> client.player.respawn());
			context.waitForScreen(EmbarkScreen.class);
			context.runOnClient(client -> ClientPlayNetworking.send(new EmbarkPayloads.SetOut(HOME, Loadout.EMPTY, "")));
			arrive(context);
			game.getServer().runCommand("gamemode creative @a");
			waitFor(context, game, player -> LegendScenes.lookAt(player, true), "there is no grave");
			context.waitTicks(240);
			game.getServer().runOnServer(server -> LegendScenes.lookAt(player(server), true));
			context.waitTicks(5);
			picture(context, "legend-grave");
		}
	}

	/** Closes the journal that greets a new character. */
	private static void arrive(ClientGameTestContext context) {
		context.waitFor(client -> client.gui.screen() instanceof JournalScreen, 1200);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	private static void openLegend(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitForScreen(JournalScreen.class);
		context.waitTicks(5);
		// "Legend" is right above "Faith".
		click(context, 270, 166);
		context.waitTicks(10);
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, Predicate<ServerPlayer> condition, String problem) {
		for (int waited = 0; waited < 2400; waited += 10) {
			if (game.getServer().computeOnServer(server -> condition.test(player(server)))) return;
			context.waitTicks(10);
		}
		picture(context, "legend-problem");
		throw new IllegalStateException(problem);
	}

	private static void check(TestSingleplayerContext game, Predicate<ServerPlayer> condition, String problem) {
		if (!game.getServer().computeOnServer(server -> condition.test(player(server)))) throw new IllegalStateException(problem);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void click(ClientGameTestContext context, int x, int y) {
		int left = (1920 / SCALE - Look.WIDTH) / 2, top = (1080 / SCALE - Look.HEIGHT - Look.TAB + 4) / 2 + Look.TAB - 4;
		context.getInput().setCursorPos((left + x) * SCALE, (top + y) * SCALE);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
