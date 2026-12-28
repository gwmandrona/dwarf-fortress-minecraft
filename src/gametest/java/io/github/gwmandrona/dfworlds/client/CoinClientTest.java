package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.civic.CivicScenes;
import io.github.gwmandrona.dfworlds.story.BountyScenes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Visits a bank, finds something rare and is promised a reward in a real client, and takes pictures. */
public class CoinClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "difficulty peaceful",
				"gamerule advance_time false", "gamerule spawn_mobs false", "time set 6000", "df coins 237", "give @p minecraft:emerald 12"}) {
				game.getServer().runCommand(command.startsWith("df") ? "execute as @p run " + command : command);
			}
			game.getServer().runOnServer(server -> CivicScenes.waitOutside(player(server)));
			waitFor(context, () -> game.getServer().computeOnServer(server -> CivicScenes.hasBanker(player(server))), "nobody keeps a bank here");
			game.getServer().runOnServer(server -> CivicScenes.visitBanker(player(server)));
			context.waitTicks(60);
			waitFor(context, () -> game.getServer().computeOnServer(server -> CivicScenes.hasBanker(player(server))), "the banker has left");
			game.getServer().runOnServer(server -> CivicScenes.talkToBanker(player(server)));
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(5);
			picture(context, "coins-banker");
			pick(context, "bank.half");
			pick(context, "bank.gems");
			picture(context, "coins-banker-kept");
			close(context);
			context.waitTicks(10);
			picture(context, "coins-purse");

			game.getServer().runOnServer(server -> BountyScenes.visitGiver(player(server)));
			waitFor(context, () -> game.getServer().computeOnServer(server -> BountyScenes.bringGiver(player(server))), "nobody asks for help");
			context.waitTicks(20);
			game.getServer().runOnServer(server -> BountyScenes.bringGiver(player(server)));
			context.waitTicks(10);
			game.getServer().runOnServer(server -> BountyScenes.talkToGiver(player(server)));
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(5);
			picture(context, "coins-quest");
			close(context);
			game.getServer().runOnServer(server -> BountyScenes.finish(player(server)));
			game.getServer().runOnServer(server -> BountyScenes.talkToGiver(player(server)));
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(5);
			picture(context, "coins-reward");
			context.getInput().pressKey(InputConstants.KEY_1);
			context.waitTicks(10);
			close(context);

			context.runOnClient(client -> client.gui.hud.getChat().clearMessages(true));
			for (String tier : new String[] {"rare", "storied", "unique"}) {
				game.getServer().runCommand("execute as @p run df loot " + tier);
			}
			context.waitTicks(8);
			picture(context, "coins-finds");
			context.waitTicks(60);
			context.getInput().pressKey(InputConstants.KEY_E);
			context.waitTicks(10);
			picture(context, "coins-inventory");
		}
	}

	private interface Condition {
		boolean holds();
	}

	private static void waitFor(ClientGameTestContext context, Condition condition, String otherwise) {
		for (int i = 0; !condition.holds(); i++) {
			check(i < 60, otherwise);
			context.waitTicks(10);
		}
	}

	/** Answers with the reply that has this id. */
	private static void pick(ClientGameTestContext context, String id) {
		context.runOnClient(client -> check(client.gui.screen() instanceof TalkScreen talk && talk.choose(id), "cannot say " + id));
		context.waitTicks(10);
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
