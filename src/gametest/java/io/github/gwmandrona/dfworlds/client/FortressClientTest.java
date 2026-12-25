package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.fortress.Job;
import io.github.gwmandrona.dfworlds.fortress.PlanKind;
import io.github.gwmandrona.dfworlds.story.FortressGameTest;
import java.util.Set;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Founds a fortress in a real client, gives its settlers work, sees it attacked, and takes pictures. */
public class FortressClientTest implements FabricClientGameTest {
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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 1000",
				"gamerule advance_time false", "gamerule spawn_mobs false"}) {
				game.getServer().runCommand(command);
			}
			journal(context, "fortress-how-to");
			game.getServer().runOnServer(server -> FortressGameTest.buildInTheWild(player(server)));
			context.waitTicks(200);
			picture(context, "fortress-bell");
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(FoundingScreen.class);
			context.waitTicks(3);
			picture(context, "fortress-founding");
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitFor(client -> client.gui.screen() == null);
			waitFor(context, game, 1800, level -> FortressGameTest.arrived(level) == 5, "the settlers did not arrive");
			stand(context, game, 0, 9, 11, 180, 30);
			picture(context, "fortress-settlers");

			game.getServer().runOnServer(server -> FortressGameTest.work(player(server), Job.FARMER, Job.COOK, Job.MASON, Job.GUARD, Job.SMITH));
			context.waitTicks(200);
			picture(context, "fortress-work");
			journal(context, "fortress-page");

			game.getServer().runOnServer(server -> FortressGameTest.prepareOrders(player(server), Job.MASON, Job.MINER, Job.MASON, Job.MINER, Job.FARMER));
			click(context, game, -5, 3);
			click(context, game, -11, 9);
			context.waitForScreen(OrderScreen.class);
			context.getInput().setCursorPos(100, 100);
			context.waitTicks(3);
			picture(context, "fortress-order-dig");
			context.runOnClient(client -> ((OrderScreen) client.gui.screen()).choose(PlanKind.HOUSE, "stone_bricks"));
			stand(context, game, -4, 6, 15, 150, 35);
			picture(context, "fortress-order-house");
			context.getInput().pressKey(InputConstants.KEY_RETURN);
			context.waitFor(client -> client.gui.screen() == null);
			waitFor(context, game, 100, level -> FortressGameTest.orders(level) == 1, "the order did not arrive");
			game.getServer().runOnServer(server -> FortressGameTest.orderMore(player(server)));
			stand(context, game, 3, 7, 0, 0, 40);
			context.waitTicks(400);
			picture(context, "fortress-dig-and-build");
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			InterfaceClientTest.openTab(context, JournalScreen.Tab.FORTRESS);
			context.waitTicks(10);
			context.runOnClient(client -> ((JournalScreen) client.gui.screen()).fortress().showOrders());
			context.waitTicks(3);
			picture(context, "fortress-orders");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);
			waitFor(context, game, 6000, level -> FortressGameTest.orders(level) == 0, "the settlers do not finish");
			stand(context, game, 1, 7, -2, 20, 40);
			picture(context, "fortress-built");

			game.getServer().runOnServer(server -> FortressGameTest.prepareCourt(player(server)));
			journal(context, "fortress-noble");
			stand(context, game, 1, 1, 6, 180, 10);
			game.getServer().runOnServer(server -> FortressGameTest.bringTraders(player(server)));
			waitFor(context, game, 1200, FortressGameTest::tradersRest, "the traders do not arrive");
			game.getServer().runOnServer(server -> FortressGameTest.deal(player(server), false));
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(3);
			picture(context, "fortress-deal");
			game.getServer().runOnServer(server -> FortressGameTest.deal(player(server), true));
			context.waitTicks(10);
			picture(context, "fortress-agreed");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			InterfaceClientTest.openTab(context, JournalScreen.Tab.FORTRESS);
			context.waitTicks(10);
			context.runOnClient(client -> ((JournalScreen) client.gui.screen()).fortress().showTrade());
			context.waitTicks(3);
			picture(context, "fortress-trade");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);

			game.getServer().runOnServer(server -> FortressGameTest.besiege(player(server).level()));
			waitFor(context, game, 1200, level -> !FortressGameTest.raiders(level).isEmpty(), "no enemies came");
			waitFor(context, game, 1200, level -> FortressGameTest.raiders(level).isEmpty()
				|| FortressGameTest.raiders(level).stream().anyMatch(r -> r.blockPosition().closerThan(FortressGameTest.bellOf(level), 16)), "the enemies do not reach the bell");
			picture(context, "fortress-siege");
			context.waitTicks(100);
			picture(context, "fortress-siege-later");
			journal(context, "fortress-page-siege");
		}
	}

	private static void journal(ClientGameTestContext context, String name) {
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitForScreen(JournalScreen.class);
		InterfaceClientTest.openTab(context, JournalScreen.Tab.FORTRESS);
		context.waitTicks(10);
		picture(context, name);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	/** Uses what the player holds on the ground, this far from the bell. */
	private static void click(ClientGameTestContext context, TestSingleplayerContext game, int dx, int dz) {
		stand(context, game, dx, 2, dz, 0, 90);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(5);
	}

	/** In the air, this far from the bell. */
	private static void stand(ClientGameTestContext context, TestSingleplayerContext game, int dx, int dy, int dz, float yaw, float pitch) {
		game.getServer().runOnServer(server -> {
			ServerPlayer player = player(server);
			BlockPos bell = FortressGameTest.bellOf(player.level());
			player.getAbilities().flying = true;
			player.onUpdateAbilities();
			player.teleportTo(player.level(), bell.getX() + dx + 0.5, bell.getY() + dy, bell.getZ() + dz + 0.5, Set.of(), yaw, pitch, true);
		});
		context.waitTicks(20);
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, int ticks, Predicate<ServerLevel> condition, String problem) {
		for (int waited = 0; waited < ticks; waited += 10) {
			if (game.getServer().computeOnServer(server -> condition.test(player(server).level()))) return;
			context.waitTicks(10);
		}
		picture(context, "fortress-problem");
		throw new IllegalStateException(problem);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
