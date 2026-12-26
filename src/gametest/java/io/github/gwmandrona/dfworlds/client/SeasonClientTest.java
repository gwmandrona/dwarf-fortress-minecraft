package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.season.Season;
import io.github.gwmandrona.dfworlds.story.ScarcityScenes;
import io.github.gwmandrona.dfworlds.story.SeasonScenes;
import io.github.gwmandrona.dfworlds.story.WildsScenes;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Watches a year go by in a real client, goes to a festival, and takes pictures. */
public class SeasonClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		size(context, true);
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 3000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false", "gamerule dfworlds:strange_moods false", "gamerule dfworlds:seasons true", "gamerule dfworlds:festivals true"}) {
				game.getServer().runCommand(command);
			}
			BlockPos forest = game.getServer().computeOnServer(server -> WildsScenes.land(player(server).level(), biome -> biome.endsWith(":forest") || biome.endsWith("birch_forest"), tile -> true));
			view(context, game, forest, "season-spring");
			if (ClientSeason.season() != Season.SPRING) throw new AssertionError("The client thinks it is " + ClientSeason.season());
			onServer(game, player -> SeasonScenes.turn(player, Season.SUMMER, false));
			view(context, game, forest, "season-summer");
			onServer(game, player -> SeasonScenes.turn(player, Season.AUTUMN, true));
			view(context, game, forest, "season-autumn");

			// Autumn in town.
			int town = game.getServer().computeOnServer(server -> SeasonScenes.snowyTown(player(server)));
			onServer(game, player -> SeasonScenes.visit(player, town));
			pause(context, 260);
			onServer(game, player -> SeasonScenes.celebrate(player, town));
			pause(context, 1300);
			onServer(game, player -> SeasonScenes.lookAtPole(player, town, 13, 4, 1));
			context.waitTicks(40);
			picture(context, "festival-square");
			if (ClientSeason.festival().isEmpty()) throw new AssertionError("The client knows of no festival");
			UUID someone = game.getServer().computeOnServer(server -> ScarcityScenes.someone(player(server), town));
			game.getServer().runOnServer(server -> MoodClientTest.face(server, someone));
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(3);
			InterfaceClientTest.reply(context, "festival.ask");
			context.waitTicks(10);
			picture(context, "festival-talk");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			onServer(game, player -> SeasonScenes.race(player, town));
			context.waitTicks(30);
			picture(context, "festival-race");
			onServer(game, player -> SeasonScenes.lookAtPole(player, town, 15, 1, 19));
			game.getServer().runCommand("time set 14000");
			pause(context, 300);
			for (int i = 0; i < 3; i++) {
				waitFor(context, game, 3000, SeasonScenes::isRocketUp, "no fireworks");
				while (game.getServer().computeOnServer(server -> SeasonScenes.isRocketUp(player(server)))) context.waitTick();
				context.waitTicks(9);
				picture(context, "festival-night-" + i);
			}
			game.getServer().runCommand("time set 3000");

			// Nobody sees the first snow, so it all comes at once.
			leave(game, forest);
			onServer(game, player -> SeasonScenes.winter(player, forest, true));
			pause(context, 40);
			waitFor(context, game, 3000, player -> SeasonScenes.isDone(player.level(), forest, 3), "it does not snow");
			game.getServer().runCommand("weather clear");
			view(context, game, forest, "season-winter-hard");
			game.getServer().runCommand("weather rain");
			game.getServer().runOnServer(server -> WildsScenes.look(player(server), forest, 7, 9, 1));
			pause(context, 200);
			context.waitTicks(60);
			picture(context, "season-snowfall");
			game.getServer().runCommand("weather clear");
			onServer(game, player -> SeasonScenes.visit(player, town));
			pause(context, 700);
			onServer(game, player -> SeasonScenes.lookAtPole(player, town, 20, 14, 1));
			waitFor(context, game, 3000, player -> SeasonScenes.isDone(player.level(), SeasonScenes.middleOf(player, town), 2), "it does not snow in town");
			pause(context, 200);
			picture(context, "season-winter-town");
			onServer(game, player -> {
				SeasonScenes.celebrate(player, town);
			});
			pause(context, 900);
			onServer(game, player -> SeasonScenes.lookAtPole(player, town, 12, 3, 1));
			context.waitTicks(40);
			picture(context, "festival-winter");
		}
	}

	/** Land that nobody sees changes at once. It has to stay loaded, though. */
	private static void leave(TestSingleplayerContext game, BlockPos from) {
		game.getServer().runCommand("forceload add %d %d %d %d".formatted(from.getX() - 72, from.getZ() - 72, from.getX() + 72, from.getZ() + 72));
		game.getServer().runOnServer(server -> WildsScenes.look(player(server), from, 300, 0, 12));
	}

	private static void view(ClientGameTestContext context, TestSingleplayerContext game, BlockPos at, String name) {
		game.getServer().runOnServer(server -> WildsScenes.look(player(server), at, 26, 30, 12));
		pause(context, 320);
		picture(context, name);
	}

	/** While nothing is to be seen, a small window saves most of the drawing. */
	private static void size(ClientGameTestContext context, boolean large) {
		context.runOnClient(client -> client.getWindow().setWindowed(large ? 1920 : 320, large ? 1080 : 180));
		context.waitTicks(3);
	}

	private static void pause(ClientGameTestContext context, int ticks) {
		size(context, false);
		context.waitTicks(ticks);
		size(context, true);
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, int ticks, Predicate<ServerPlayer> condition, String problem) {
		size(context, false);
		for (int waited = 0; waited < ticks; waited += 10) {
			if (game.getServer().computeOnServer(server -> condition.test(player(server)))) {
				size(context, true);
				return;
			}
			context.waitTicks(10);
		}
		throw new AssertionError(problem);
	}

	private static ServerPlayer player(net.minecraft.server.MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) { game.getServer().runOnServer(server -> action.accept(player(server))); }

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
