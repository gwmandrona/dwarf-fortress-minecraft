package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.story.WildsScenes;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Sees a forest turn evil, heal and become a hunting ground, meets the beast there, and takes pictures. */
public class WildsClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.options.renderDistance().set(8));
		size(context, true);
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 2000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false", "gamerule dfworlds:wild_lands true", "gamerule dfworlds:prowlers true"}) {
				game.getServer().runCommand(command);
			}
			BlockPos forest = game.getServer().computeOnServer(server -> WildsScenes.land(player(server).level(), biome -> biome.endsWith(":forest") || biome.endsWith("taiga"), tile -> true));
			view(context, game, forest, "wilds-before");

			// This time it happens before the player's eyes.
			shift(game, "evil");
			waitFor(context, game, 3000, player -> WildsScenes.isDone(player.level(), forest, 3), "the land does not wither");
			view(context, game, forest, "wilds-evil");
			game.getServer().runOnServer(server -> WildsScenes.look(player(server), forest, 8, 10, 2));
			pause(context, 260);
			picture(context, "wilds-evil-close");

			shift(game, "heal");
			leave(game, forest);
			waitFor(context, game, 3000, player -> WildsScenes.isDone(player.level(), forest, 3), "the land does not heal");
			view(context, game, forest, "wilds-healed");

			shift(game, "beast");
			leave(game, forest);
			waitFor(context, game, 3000, player -> WildsScenes.isDone(player.level(), forest, 3), "the land has no marks");
			view(context, game, forest, "wilds-hunted");
			game.getServer().runOnServer(server -> WildsScenes.look(player(server), forest, 6, 8, 2));
			pause(context, 260);
			picture(context, "wilds-hunted-close");

			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			InterfaceClientTest.openTab(context, JournalScreen.Tab.MAP);
			context.waitTicks(20);
			picture(context, "wilds-map");
			context.runOnClient(client -> client.gui.setScreen(null));

			// Out in the open, face to face.
			BlockPos plain = game.getServer().computeOnServer(server -> WildsScenes.land(player(server).level(), biome -> biome.contains("plains") || biome.contains("savanna"), tile -> true));
			game.getServer().runOnServer(server -> WildsScenes.look(player(server), plain, 1, 1, 0));
			pause(context, 200);
			shift(game, "beast");
			leave(game, plain);
			waitFor(context, game, 3000, player -> WildsScenes.isDone(player.level(), plain, 2), "the plain has no marks");
			game.getServer().runOnServer(server -> WildsScenes.look(player(server), plain, 1, 1, 0));
			game.getServer().runCommand("gamemode survival @a");
			game.getServer().runCommand("effect give @a minecraft:resistance infinite 4 true");
			context.waitTicks(20);
			if (!game.getServer().computeOnServer(server -> WildsScenes.hunt(player(server)))) throw new IllegalStateException("No beast hunts here");
			context.waitTicks(30);
			picture(context, "wilds-warning");
			waitFor(context, game, 400, player -> WildsScenes.hunter(player.level()) != null, "the beast does not come");
			for (int i = 0; i < 8; i++) {
				game.getServer().runOnServer(server -> {
					var beast = WildsScenes.hunter(player(server).level());
					if (beast != null) player(server).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, beast.getEyePosition());
				});
				context.waitTicks(10);
				if (i == 2 || i == 5) picture(context, "wilds-beast-" + i);
			}
		}
	}

	private static void shift(TestSingleplayerContext game, String how) {
		if (!game.getServer().computeOnServer(server -> WildsScenes.shift(player(server), how))) throw new IllegalStateException("The land does not change: " + how);
	}

	/** Land that nobody sees changes at once. It has to stay loaded, though. */
	private static void leave(TestSingleplayerContext game, BlockPos from) {
		game.getServer().runCommand("forceload add %d %d %d %d".formatted(from.getX() - 72, from.getZ() - 72, from.getX() + 72, from.getZ() + 72));
		game.getServer().runOnServer(server -> WildsScenes.look(player(server), from, 112, 0, 12));
	}

	/** From above, once the chat has faded. */
	private static void view(ClientGameTestContext context, TestSingleplayerContext game, BlockPos at, String name) {
		game.getServer().runOnServer(server -> WildsScenes.look(player(server), at, 26, 30, 12));
		pause(context, 260);
		picture(context, name);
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

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, int ticks, Predicate<ServerPlayer> condition, String problem) {
		size(context, false);
		for (int waited = 0; waited < ticks; waited += 10) {
			if (game.getServer().computeOnServer(server -> condition.test(player(server)))) {
				size(context, true);
				return;
			}
			context.waitTicks(10);
		}
		picture(context, "wilds-problem");
		throw new IllegalStateException(problem);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
