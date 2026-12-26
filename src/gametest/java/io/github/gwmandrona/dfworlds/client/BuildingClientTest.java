package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.story.BuildingScenes;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.level.ServerPlayer;

/** Puts up every kind of building side by side in a real client, and takes pictures of them from outside and inside. */
public class BuildingClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> {
			client.getWindow().setWindowed(1600, 900);
			client.gui.hud.toggle();
			client.options.renderDistance().set(12);
		});
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(true).adjustSettings(settings -> {
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			for (String command : new String[] {"gamerule send_command_feedback false", "time set 3500", "gamerule advance_time false", "gamerule spawn_mobs false"}) {
				game.getServer().runCommand(command);
			}
			List<BuildingScenes.View> views = game.getServer().computeOnServer(server -> BuildingScenes.build(server.overworld()));
			for (BuildingScenes.View view : views) {
				game.getServer().runOnServer(server -> {
					ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
					player.getAbilities().flying = true;
					player.onUpdateAbilities();
					player.teleportTo(player.level(), view.x(), view.y(), view.z(), Set.of(), view.yaw(), view.pitch(), true);
				});
				context.waitTicks(view.ticks());
				context.takeScreenshot(TestScreenshotOptions.of("building-" + view.name()).disableCounterPrefix());
			}
		}
	}
}
