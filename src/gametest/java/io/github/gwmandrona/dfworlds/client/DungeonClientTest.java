package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.story.DungeonScenes;
import java.util.Locale;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Goes down into the dungeons of a real world, as the land really has them, and takes pictures. */
public class DungeonClientTest implements FabricClientGameTest {
	private static final String[][] ROOMS = {
		{"TOMB", "FOYER", "GALLERY", "NAVE", "TRAPS", "STEPS", "RIDDLE", "SHRINE", "MASTER", "HOARD"},
		{"VAULT", "RIDDLE", "GUARDS", "MASTER"}, {"MAZE", "LABYRINTH", "MASTER"}, {"LOST", "FOYER", "GUARDS", "MASTER"}, {"DEN", "LARDER", "MASTER"}};

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.options.renderDistance().set(7));
		size(context, false);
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
			String fitting = game.getServer().computeOnServer(server -> DungeonScenes.count(player(server)));
			System.out.println("Dungeons that fit into the land: " + fitting);
			for (String[] rooms : ROOMS) {
				String make = rooms[0];
				if (!fitting.contains(make)) throw new IllegalStateException("No " + make + " fits into the land: " + fitting);
				System.out.println("Dungeon " + make + ": " + game.getServer().computeOnServer(server -> DungeonScenes.tell(player(server), make)));
				game.getServer().runOnServer(server -> DungeonScenes.above(player(server), make));
				picture(context, make + "-above", 200);
				for (int i = 1; i < rooms.length; i++) {
					String role = rooms[i];
					if (game.getServer().computeOnServer(server -> DungeonScenes.enter(player(server), make, role, false)) >= 0) picture(context, make + "-" + role, 60);
				}
			}
		} finally {
			DfWorldsMod.startIn(before);
		}
	}

	private static void picture(ClientGameTestContext context, String name, int ticks) {
		context.waitTicks(ticks);
		// What it says on the screen belongs into the first pictures only.
		boolean bare = !name.endsWith("FOYER");
		context.runOnClient(client -> {
			if (client.gui.hud.isHidden() != bare) client.gui.hud.toggle();
		});
		size(context, true);
		context.takeScreenshot(TestScreenshotOptions.of("dungeon-" + name.toLowerCase(Locale.ROOT)).disableCounterPrefix());
		size(context, false);
	}

	/** While nothing is to be seen, a small window saves most of the drawing, which takes longest where there is no graphics card. */
	private static void size(ClientGameTestContext context, boolean large) {
		context.runOnClient(client -> client.getWindow().setWindowed(large ? 1920 : 320, large ? 1080 : 180));
		context.waitTicks(3);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }
}
