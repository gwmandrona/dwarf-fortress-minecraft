package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.rune.Great;
import io.github.gwmandrona.dfworlds.rune.RunePayloads.Page;
import io.github.gwmandrona.dfworlds.rune.RuneScenes;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/** Reads a runestone, looks through the notes, carves a sword in a real client, and takes pictures. */
public class RuneClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> {
			client.getWindow().setWindowed(1920, 1080);
			client.options.renderDistance().set(8);
		});
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "difficulty normal", "gamerule advance_time false", "gamerule spawn_mobs false", "time set 13200", "kill @e[type=!player]"}) {
				game.getServer().runCommand(command);
			}
			game.getServer().runOnServer(server -> RuneScenes.clear(player(server)));
			context.waitTicks(100);
			picture(context, "rune-stones");

			game.getServer().runOnServer(server -> RuneScenes.study(player(server)));
			game.getServer().runOnServer(server -> RuneScenes.openNotes(player(server)));
			context.waitForScreen(RuneScreen.class);
			context.waitTicks(5);
			picture(context, "rune-notes");
			int open = context.computeOnClient(client -> java.util.stream.IntStream.range(0, 24).filter(s -> RuneScreen.knownForTest().isSeen(s) && RuneScreen.knownForTest().known(s) == null).findFirst().orElseThrow());
			show(context, Page.RUNES, open, -1, "rune-candidates");
			show(context, Page.STONES, open, 1, "rune-reading");
			show(context, Page.RULES, open, -1, "rune-rules");
			context.runOnClient(client -> client.gui.screen().onClose());

			game.getServer().runOnServer(server -> RuneScenes.equip(player(server)));
			context.waitTicks(10);
			context.runOnClient(client -> client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND));
			context.waitForScreen(RuneScreen.class);
			context.waitTicks(5);
			context.getInput().setCursorPos(5, 5);
			context.waitTicks(2);
			picture(context, "rune-bench");
			List<Integer> signs = game.getServer().computeOnServer(server -> RuneScenes.wildfire(player(server).level()));
			context.runOnClient(client -> ((RuneScreen) client.gui.screen()).putForTest(signs));
			context.waitTicks(3);
			picture(context, "rune-carving");
			context.runOnClient(client -> ((RuneScreen) client.gui.screen()).carveForTest());
			context.waitTicks(20);
			check(game.getServer().computeOnServer(server -> RuneScenes.isCarved(player(server))), "nothing was carved");
			check(context.computeOnClient(client -> ((RuneScreen) client.gui.screen()).benchForTest().signs().equals(signs)), "the screen does not show it");
			picture(context, "rune-carved");
			show(context, Page.RULES, open, -1, "rune-rules-known");
			context.runOnClient(client -> client.gui.screen().onClose());
			context.runOnClient(client -> client.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(client.player)));
			context.waitTicks(5);
			context.getInput().setCursorPos(946, 496);
			context.waitTicks(5);
			picture(context, "rune-tooltip");
			context.runOnClient(client -> client.gui.screen().onClose());

			game.getServer().runCommand("gamemode creative @a");
			game.getServer().runCommand("time set 11500");
			context.runOnClient(client -> client.gui.hud.getChat().clearMessages(false));
			for (Great word : new Great[] {Great.WILDFIRE, Great.BLIZZARD, Great.TEMPEST, Great.SANCTUARY}) {
				game.getServer().runOnServer(server -> RuneScenes.unleash(player(server), word));
				context.waitTicks(word == Great.WILDFIRE ? 7 : 24);
				picture(context, "rune-" + word.name().toLowerCase(java.util.Locale.ROOT));
				context.waitTicks(200);
			}
		}
	}

	private static void show(ClientGameTestContext context, Page page, int sign, int clue, String name) {
		context.runOnClient(client -> ((RuneScreen) client.gui.screen()).openForTest(page, sign, clue));
		context.waitTicks(3);
		picture(context, name);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static void picture(ClientGameTestContext context, String name) { context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()); }
}
