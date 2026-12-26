package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.machine.MachineScenes;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.level.ServerPlayer;

/** Builds machines in a real client, lets them run and takes pictures. In Minecraft's own flat world, because they work there too. */
public class MachineClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
		try (TestSingleplayerContext game = context.worldBuilder().adjustSettings(settings -> {
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 3500",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule advance_weather false", "weather clear", "gamemode spectator @a"}) {
				game.getServer().runCommand(command);
			}
			String[] first = {"mill", "windmill", "gate", "traps", "track"};
			for (int part = 0; part < first.length; part++) {
				int here = part;
				onServer(game, player -> MachineScenes.view(player, first[here]));
				context.waitTicks(20);
				onServer(game, player -> {
					MachineScenes.build(player, here);
					MachineScenes.view(player, first[here]);
				});
				context.waitTicks(100);
			}
			view(context, game, "track", 1);
			view(context, game, "store", 1);
			view(context, game, "traps", 1);
			view(context, game, "gate", 1);
			onServer(game, MachineScenes::attack);
			context.waitTicks(10);
			picture(context, "machines-gate-attacked");
			onServer(game, player -> {
				MachineScenes.wake(player);
				MachineScenes.pull(player);
			});
			context.waitTicks(9);
			picture(context, "machines-gate-throws");
			context.waitTicks(30);
			picture(context, "machines-gate-up");
			game.getServer().runCommand("gamemode creative @a");
			onServer(game, player -> MachineScenes.hold(player));
			view(context, game, "links", 1);
			game.getServer().runCommand("gamemode spectator @a");
			view(context, game, "mill", 2);
			view(context, game, "gears", 2);
			view(context, game, "windmill", 2);
			view(context, game, "pump", 1);
			List<String> problems = game.getServer().computeOnServer(server -> MachineScenes.problems(server.getPlayerList().getPlayers().getFirst()));
			if (!problems.isEmpty()) throw new AssertionError(problems.toString());
		}
	}

	private static void view(ClientGameTestContext context, TestSingleplayerContext game, String name, int pictures) {
		onServer(game, player -> MachineScenes.view(player, name));
		context.waitTicks(60);
		for (int i = 0; i < pictures; i++) {
			picture(context, "machines-" + name + (i == 0 ? "" : "-" + (i + 1)));
			context.waitTicks(7);
		}
	}

	private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
