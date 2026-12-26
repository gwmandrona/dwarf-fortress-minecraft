package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.story.TownScenes;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Visits one settlement of every people in the sample world, as the world made it, and takes pictures. */
public class TownClientTest implements FabricClientGameTest {
	private ClientGameTestContext context;
	private TestSingleplayerContext game;

	@Override
	public void runTest(ClientGameTestContext context) {
		this.context = context;
		context.runOnClient(client -> {
			client.getWindow().setWindowed(1600, 900);
			client.gui.hud.toggle();
			client.options.renderDistance().set(10);
		});
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			this.game = game;
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 2500",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false"}) {
				game.getServer().runCommand(command);
			}
			town(5, "town", 45, 60, 40);
			picture("town-street", player -> TownScenes.street(player, 5, 0, 14, 0, -20, 1));
			picture("town-side", player -> TownScenes.street(player, 5, 8, 24, -30, -8, 6));
			town(6, "jungle", -45, 60, 40);
			town(7, "hamlet", 30, 45, 24);
			picture("hamlet-street", player -> TownScenes.street(player, 7, 8, 22, -8, -8, 2));
			town(11, "elves", 35, 45, 26);
			picture("elves-street", player -> TownScenes.street(player, 11, 8, 24, -8, -8, 3));
			town(13, "goblins", 45, 60, 40);
			picture("goblins-street", player -> TownScenes.street(player, 13, 8, 24, -8, -8, 4));
			town(3, "hillocks", 35, 45, 24);
			picture("hillocks-street", player -> TownScenes.street(player, 3, 8, 22, -8, -8, 3));
			town(1, "gate", 20, 32, 14);
			picture("halls", player -> TownScenes.hall(player, 1, 8, 4, 9, -8, -9, 10));
			picture("halls-high", player -> TownScenes.hall(player, 1, -9, 9, -9, 9, 9, 25));
			picture("halls-passage", player -> TownScenes.hall(player, 1, 0, 1, 20, 0, 40, 0));
			town(18, "ruins", 25, 35, 20);
			town(20, "tower", 25, 35, 22);
			town(25, "camp", 14, 18, 10);
			town(10, "monastery", 25, 35, 20);
			game.getServer().runOnServer(server -> System.out.println("About " + TownScenes.about(server.overworld(), 5)));
		}
	}

	private void town(int site, String name, int dx, int dz, int up) { picture(name, player -> TownScenes.above(player, site, dx, dz, up)); }

	private void picture(String name, Consumer<ServerPlayer> place) {
		long begun = System.nanoTime();
		game.getServer().runOnServer(server -> place.accept(server.getPlayerList().getPlayers().getFirst()));
		context.waitTicks(5);
		context.waitFor(client -> {
			int x = client.player.chunkPosition().x(), z = client.player.chunkPosition().z();
			for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) if (!client.level.hasChunk(x + dx, z + dz)) return false;
			return true;
		}, 1200);
		context.waitTicks(50);
		System.out.println("Picture " + name + " after " + (System.nanoTime() - begun) / 1_000_000 + " ms");
		context.takeScreenshot(TestScreenshotOptions.of("towns-" + name).disableCounterPrefix());
	}
}
