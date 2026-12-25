package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.husbandry.AnimalScenes;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Looks at caged animals, gives orders and rides in a real client, and takes pictures. */
public class AnimalClientTest implements FabricClientGameTest {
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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 5000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "weather clear", "gamerule advance_weather false"}) {
				game.getServer().runCommand(command);
			}
			onServer(game, AnimalScenes::toMeadow);
			onServer(game, AnimalScenes::showCages);
			context.waitTicks(80);
			picture(context, "animals-cages");
			onServer(game, AnimalScenes::talkToCaged);
			context.waitForScreen(AnimalScreen.class);
			context.waitTicks(10);
			picture(context, "animals-caged-talk");
			context.setScreen(() -> null);
			onServer(game, AnimalScenes::showAll);
			context.waitTicks(40);
			picture(context, "animals-all");
			onServer(game, AnimalScenes::talkToBear);
			context.waitForScreen(AnimalScreen.class);
			context.waitTicks(10);
			picture(context, "animals-orders");
			context.setScreen(() -> null);
			for (String species : new String[] {"ELK_BIRD", "BEAR", "GIANT_CAVE_SPIDER", "BEAK_DOG", "CAVE_DRAGON"}) {
				ride(context, game, species);
			}
			climb(context, game, "ELK_BIRD", 1);
			climb(context, game, "GIANT_CAVE_SPIDER", 5);
			onServer(game, AnimalScenes::showCavalry);
			context.waitTicks(40);
			picture(context, "animals-cavalry");
			game.getServer().runCommand("gamemode survival @a");
			onServer(game, AnimalScenes::fight);
			context.waitTicks(25);
			picture(context, "animals-fight");
		}
	}

	private static void ride(ClientGameTestContext context, TestSingleplayerContext game, String species) {
		onServer(game, player -> AnimalScenes.ride(player, species));
		context.waitTicks(20);
		context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		context.getInput().holdKeyFor(options -> options.keyUp, 40);
		picture(context, "animals-ride-" + species.toLowerCase());
		double far = game.getServer().computeOnServer(server -> AnimalScenes.ridden(server.getPlayerList().getPlayers().getFirst()));
		context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		System.out.println("Rode " + far + " blocks on " + species);
		if (far < 4) {
			throw new AssertionError("The player rode only " + far + " blocks on " + species);
		}
	}

	private static void climb(ClientGameTestContext context, TestSingleplayerContext game, String species, int height) {
		onServer(game, player -> AnimalScenes.rideAtWall(player, species));
		context.waitTicks(20);
		context.getInput().holdKeyFor(options -> options.keyUp, 60);
		double up = game.getServer().computeOnServer(server -> AnimalScenes.climbed(server.getPlayerList().getPlayers().getFirst()));
		System.out.println("Climbed " + up + " blocks on " + species);
		if (up < height - 0.1) {
			throw new AssertionError("The player got only " + up + " blocks up on " + species);
		}
	}

	private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
