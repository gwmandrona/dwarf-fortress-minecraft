package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.creature.BeastScenes;
import io.github.gwmandrona.dfworlds.story.NightScenes;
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
import net.minecraft.world.entity.Entity;

/** Meets night trolls, experiments and bogeymen in a real client, and takes pictures. */
public class NightClientTest implements FabricClientGameTest {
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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 6000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false", "gamerule dfworlds:prowlers false", "gamerule dfworlds:night_creatures true"}) {
				game.getServer().runCommand(command);
			}
			context.runOnClient(client -> client.gui.hud.toggle());
			onServer(game, player -> BeastScenes.show(player, NightScenes.forms(), 2));
			context.waitTicks(60);
			picture(context, "night-forms");
			context.runOnClient(client -> client.gui.hud.toggle());

			game.getServer().runOnServer(MoodClientTest::visit);
			context.waitTicks(200);
			// Dusk leaves enough light for a picture.
			game.getServer().runCommand("time set 13200");
			context.waitTicks(20);
			onServer(game, player -> {
				String told = NightScenes.send(player, "troll");
				if (!told.contains("comes")) throw new IllegalStateException(told);
			});
			context.waitTicks(20);
			picture(context, "night-warning");
			waitFor(context, game, 1600, NightScenes::carries, "nobody is carried off");
			onServer(game, player -> NightScenes.watch(player, NightScenes.troll(player), 5));
			context.waitTicks(4);
			picture(context, "night-snatched");
			// It walks away with them, watched or not.
			context.waitTicks(100);
			onServer(game, player -> NightScenes.watch(player, NightScenes.troll(player), 4));
			context.waitTicks(4);
			picture(context, "night-carried");
			onServer(game, player -> {
				player.teleportTo(player.getX() + 70, player.getY() + 30, player.getZ());
			});
			waitFor(context, game, 1200, player -> NightScenes.troll(player) == null, "the troll does not get away");
			context.waitTicks(10);
			picture(context, "night-gone");

			BlockPos haunt = game.getServer().computeOnServer(server -> NightScenes.haunt(server.getPlayerList().getPlayers().getFirst()));
			game.getServer().runCommand("tp @p " + haunt.getX() + " " + (haunt.getY() + 30) + " " + haunt.getZ());
			context.waitTicks(200);
			game.getServer().runCommand("execute as @p at @s positioned over motion_blocking_no_leaves run tp @s ~ ~ ~");
			game.getServer().runCommand("gamemode survival @a");
			game.getServer().runCommand("effect give @a minecraft:resistance infinite 4 true");
			context.waitTicks(20);
			onServer(game, player -> {
				String told = NightScenes.send(player, "experiment");
				if (!told.contains("comes")) throw new IllegalStateException(told);
			});
			waitFor(context, game, 400, player -> NightScenes.nearest(player) != null, "no experiment comes");
			meet(context, game, "night-experiments");
			game.getServer().runCommand("execute as @p at @s run kill @e[type=!player,distance=..60]");
			context.waitTicks(30);
			onServer(game, NightScenes::bogeymen);
			waitFor(context, game, 100, player -> NightScenes.nearest(player) != null, "no bogeymen come");
			meet(context, game, "night-bogeymen");
		}
	}

	/** Waits until something is close, and looks at it. */
	private static void meet(ClientGameTestContext context, TestSingleplayerContext game, String name) {
		waitFor(context, game, 300, player -> {
			Entity nearest = NightScenes.nearest(player);
			return nearest != null && nearest.distanceTo(player) < 6;
		}, name + ": it does not come close");
		onServer(game, player -> player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, NightScenes.nearest(player).getEyePosition()));
		context.waitTicks(3);
		picture(context, name);
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, int ticks, Predicate<ServerPlayer> condition, String problem) {
		// A small window saves most of the drawing.
		size(context, false);
		for (int waited = 0; waited < ticks; waited += 5) {
			if (game.getServer().computeOnServer(server -> condition.test(server.getPlayerList().getPlayers().getFirst()))) {
				size(context, true);
				return;
			}
			context.waitTicks(5);
			if (waited > 300 && problem.contains("carried off") && game.getServer().computeOnServer(server -> NightScenes.troll(server.getPlayerList().getPlayers().getFirst()) == null)) break;
		}
		size(context, true);
		picture(context, "night-problem");
		throw new IllegalStateException(problem + ": " + game.getServer().computeOnServer(server -> NightScenes.state(server.getPlayerList().getPlayers().getFirst())));
	}

	private static void size(ClientGameTestContext context, boolean large) {
		context.runOnClient(client -> client.getWindow().setWindowed(large ? 1920 : 320, large ? 1080 : 180));
		context.waitTicks(2);
	}

	private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void picture(ClientGameTestContext context, String name) { context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()); }
}
