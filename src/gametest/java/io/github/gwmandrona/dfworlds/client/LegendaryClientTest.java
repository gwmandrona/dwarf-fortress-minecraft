package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.creature.LegendaryScenes;
import io.github.gwmandrona.dfworlds.monster.Breed;
import io.github.gwmandrona.dfworlds.monster.Move;
import java.util.Locale;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Draws dragons, giants and the others of their rank in a real client, standing and fighting, and takes pictures. */
public class LegendaryClientTest implements FabricClientGameTest {
	private static final int PATIENCE = 200;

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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 3000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:cavern_creatures false"}) {
				game.getServer().runCommand(command);
			}
			context.runOnClient(client -> client.gui.hud.toggle());
			for (Breed breed : Breed.values()) {
				onServer(game, player -> LegendaryScenes.portrait(player, breed, 1));
				context.waitTicks(30);
				picture(context, "legend-" + breed.name().toLowerCase(Locale.ROOT));
			}
			for (Breed breed : Breed.values()) {
				for (Move move : breed.moves()) {
					onServer(game, player -> LegendaryScenes.fight(player, breed, move));
					for (int i = 0; i < PATIENCE && !game.getServer().computeOnServer(server -> LegendaryScenes.isDoing(server.getPlayerList().getPlayers().getFirst(), move)); i++) context.waitTick();
					context.waitTicks(move.warning() * 2 / 3);
					picture(context, "legend-" + name(breed, move) + "-warning");
					context.waitTicks(move.warning() / 3 + (move == Move.SNATCH ? 25 : move == Move.FIRE ? 20 : 5));
					picture(context, "legend-" + name(breed, move));
				}
			}
		}
	}

	private static String name(Breed breed, Move move) { return (breed + "-" + move).toLowerCase(Locale.ROOT); }

	private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
