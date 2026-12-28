package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.story.ScarScenes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Walks over old battlefields and along the tracks of a beast in a real client, reads a grave, and takes pictures. */
public class ScarClientTest implements FabricClientGameTest {
	private static final String[] OVERVIEWS = {"GRAVE", "IMPALED", "TRACK", "BEAST_BONES"};

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.options.renderDistance().set(8));
		size(context, true);
		// The first world of the mod had the most battles, and beasts that ended whole towns.
		String before = DfWorldsMod.startingWorld();
		DfWorldsMod.startIn("built-in/realms_of_soul");
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 2000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false"}) {
				game.getServer().runCommand(command);
			}
			for (String sort : OVERVIEWS) {
				System.out.println("Scar with most of " + sort + ": " + game.getServer().computeOnServer(server -> ScarScenes.overlook(player(server), sort)));
				pause(context, 260);
				context.takeScreenshot(TestScreenshotOptions.of("scar-" + sort.toLowerCase(java.util.Locale.ROOT)).disableCounterPrefix());
			}
			closeUp(context, game, "GRAVE", 6, 2);
			closeUp(context, game, "HANGED", 12, 3);
			if (!game.getServer().computeOnServer(server -> ScarScenes.read(player(server), "HANGED"))) throw new IllegalStateException("There is nothing to read");
			context.waitTicks(20);
			context.takeScreenshot(TestScreenshotOptions.of("scar-read").disableCounterPrefix());
			closeUp(context, game, "MONUMENT", 12, 4);
			closeUp(context, game, "REMAINS", 4, 3);
			closeUp(context, game, "TRACK", 12, 9);
			closeUp(context, game, "WRECK", 11, 4);
			closeUp(context, game, "HEAP", 7, 3);
			closeUp(context, game, "IMPALED", 8, 2);
		} finally {
			DfWorldsMod.startIn(before);
		}
	}

	private static void closeUp(ClientGameTestContext context, TestSingleplayerContext game, String sort, int away, int up) {
		game.getServer().runOnServer(server -> ScarScenes.closeUp(player(server), sort, away, up));
		pause(context, 200);
		context.takeScreenshot(TestScreenshotOptions.of("scar-close-" + sort.toLowerCase(java.util.Locale.ROOT)).disableCounterPrefix());
	}

	/** While nothing is to be seen, a small window saves most of the drawing, which takes longest where there is no graphics card. */
	private static void size(ClientGameTestContext context, boolean large) {
		context.runOnClient(client -> client.getWindow().setWindowed(large ? 1920 : 320, large ? 1080 : 180));
		context.waitTicks(3);
	}

	private static void pause(ClientGameTestContext context, int ticks) {
		size(context, false);
		context.waitTicks(ticks);
		size(context, true);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }
}
