package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.story.PeopleScenes;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;

/** Spends a day in the largest human town of a generated world: morning, traders, evening, night and an attack. Counts what people do, and takes pictures. */
public class PeopleClientTest implements FabricClientGameTest {
	private static final List<String> RACES = List.of("HUMAN", "DWARF", "ELF", "GOBLIN");

	/** To look at only some of it: PEOPLE_SCENES=night,attack */
	private static boolean wants(String scene) {
		String only = System.getenv("PEOPLE_SCENES");
		return only == null || List.of(only.split(",")).contains(scene);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.getWindow().setWindowed(1280, 720));
		DfWorldsMod.startIn(ExportLibrary.newName(2026));
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 2500",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule advance_weather false"}) {
				game.getServer().runCommand(command);
			}
			int town = game.getServer().computeOnServer(server -> PeopleScenes.largest(player(server).level(), "HUMAN"));
			game.getServer().runOnServer(server -> PeopleScenes.square(player(server), town, 9, 9, 3));
			context.waitTicks(400);
			if (wants("morning")) {
				watch(context, game, town, "morning", 30);
				game.getServer().runOnServer(server -> PeopleScenes.square(player(server), town, 22, 4, 1));
				context.waitTicks(40);
				picture(context, "people-street");
				game.getServer().runOnServer(server -> PeopleScenes.square(player(server), town, -12, 12, 9));
				context.waitTicks(40);
				picture(context, "people-above");
			}

			if (wants("traders") && game.getServer().computeOnServer(server -> PeopleScenes.market(player(server)))) {
				game.getServer().runOnServer(server -> PeopleScenes.square(player(server), town, 9, 9, 3));
				context.waitTicks(300);
				watch(context, game, town, "traders", 20);
			} else {
				System.out.println("PEOPLE nobody trades here");
			}

			if (wants("evening")) {
				game.getServer().runCommand("time set 11500");
				game.getServer().runOnServer(server -> PeopleScenes.inside(player(server), town, TownPlan.Use.TAVERN));
				context.waitTicks(600);
				watch(context, game, town, "evening", 20);
			}

			if (wants("night")) {
				game.getServer().runCommand("time set 15000");
				game.getServer().runOnServer(server -> PeopleScenes.square(player(server), town, 9, 9, 3));
				context.waitTicks(400);
				watch(context, game, town, "night", 20);
			}

			if (wants("attack")) {
				game.getServer().runCommand("time set 6000");
				context.waitTicks(200);
				System.out.println("PEOPLE raid " + game.getServer().computeOnServer(server -> PeopleScenes.raid(player(server), town)));
				context.waitTicks(700);
				watch(context, game, town, "attack", 20);
			}
			if (wants("portraits")) portraits(context, game);
		} finally {
			DfWorldsMod.startIn(ExportLibrary.SAMPLE);
		}
	}

	private static void watch(ClientGameTestContext context, TestSingleplayerContext game, int town, String when, int seconds) {
		PeopleScenes.begin();
		for (int i = 0; i < seconds; i++) {
			context.waitTicks(20);
			game.getServer().runOnServer(server -> PeopleScenes.look(player(server).level(), town));
			if (i == seconds / 2) picture(context, "people-" + when + "-1");
		}
		picture(context, "people-" + when + "-2");
		System.out.println(game.getServer().<String, RuntimeException>computeOnServer(server -> PeopleScenes.report(player(server).level(), town, when)));
	}

	/** High above the land, on a floor of their own. */
	private static void portraits(ClientGameTestContext context, TestSingleplayerContext game) {
		game.getServer().runCommand("time set 5000");
		for (String race : RACES) {
			List<Mob> row = game.getServer().computeOnServer(server -> {
				ServerPlayer player = player(server);
				BlockPos floor = new BlockPos(player.getBlockX(), 250, player.getBlockZ());
				for (BlockPos pos : BlockPos.betweenClosed(floor.offset(-9, 0, -6), floor.offset(9, 0, 6))) player.level().setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
				for (BlockPos pos : BlockPos.betweenClosed(floor.offset(-9, 1, -6), floor.offset(9, 5, -6))) player.level().setBlockAndUpdate(pos, Blocks.DARK_OAK_PLANKS.defaultBlockState());
				player.getAbilities().flying = false;
				player.onUpdateAbilities();
				player.teleportTo(player.level(), floor.getX() + 0.5, 251, floor.getZ() + 2.5, java.util.Set.of(), 180, 8, true);
				return PeopleScenes.row(player, floor.offset(-5, 1, -3), race, 6);
			});
			context.waitTicks(40);
			picture(context, "people-row-" + race.toLowerCase(java.util.Locale.ROOT));
			game.getServer().runOnServer(server -> row.forEach(Mob::discard));
		}
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void picture(ClientGameTestContext context, String name) { context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()); }
}
