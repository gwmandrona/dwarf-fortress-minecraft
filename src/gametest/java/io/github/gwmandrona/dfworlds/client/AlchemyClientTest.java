package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.alchemy.AlchemyPayloads.Deed;
import io.github.gwmandrona.dfworlds.alchemy.AlchemyScenes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Works at an alembic in a real client, reads the notes, throws a flask, looks through the ground, and takes pictures. */
public class AlchemyClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> {
			client.getWindow().setWindowed(1920, 1080);
			client.options.renderDistance().set(8);
		});
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "difficulty normal", "gamerule advance_time false", "gamerule spawn_mobs false", "time set 6000"}) {
				game.getServer().runCommand(command);
			}
			game.getServer().runOnServer(server -> AlchemyScenes.laboratory(player(server)));
			context.waitTicks(200);
			context.runOnClient(client -> client.gui.hud.toggle());
			context.waitTicks(5);
			picture(context, "alchemy-bench");
			context.runOnClient(client -> client.gui.hud.toggle());

			game.getServer().runOnServer(server -> AlchemyScenes.study(player(server)));
			game.getServer().runOnServer(server -> AlchemyScenes.open(player(server)));
			context.waitForScreen(AlchemyScreen.class);
			context.waitTicks(3);
			picture(context, "alchemy-empty");
			for (int slot = 0; slot < 4; slot++) act(context, Deed.PUT, slot);
			context.waitTicks(5);
			check(context.computeOnClient(client -> screen(client).stillForTest().parts().size()) == 3, "the still did not take three substances");
			picture(context, "alchemy-filled");
			act(context, Deed.LIGHT, 0);
			context.waitTicks(50);
			act(context, Deed.BELLOWS, 0);
			context.waitTicks(60);
			check(context.computeOnClient(client -> screen(client).stillForTest().first() >= 0), "no smoke");
			picture(context, "alchemy-boiling");
			for (int i = 0; i < 60 && context.computeOnClient(client -> screen(client).stillForTest().lit()); i++) {
				float off = context.computeOnClient(client -> screen(client).stillForTest().fire() - screen(client).stillForTest().right());
				if (off < -8) act(context, Deed.BELLOWS, 0);
				if (off > 8) act(context, Deed.DAMPER, 0);
				context.waitTicks(10);
			}
			check(!context.computeOnClient(client -> screen(client).stillForTest().made().isEmpty()), "nothing came out");
			picture(context, "alchemy-done");
			act(context, Deed.COLLECT, 0);
			page(context, AlchemyScreen.Page.SUBSTANCES, AlchemyScenes.UNKNOWN, 0, "alchemy-substances");
			page(context, AlchemyScreen.Page.ESSENCES, "", 2, "alchemy-essences");
			page(context, AlchemyScreen.Page.TRIALS, "", 0, "alchemy-trials");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);

			game.getServer().runOnServer(server -> AlchemyScenes.fight(player(server)));
			context.waitTicks(25);
			context.getInput().pressKey(options -> options.keyUse);
			for (int i = 0; i < 40 && !game.getServer().computeOnServer(server -> AlchemyScenes.isHit(player(server))); i++) context.waitTicks(1);
			check(game.getServer().computeOnServer(server -> AlchemyScenes.isHit(player(server))), "the flask hit nobody");
			context.waitTicks(18);
			picture(context, "alchemy-flask");
			game.getServer().runOnServer(server -> AlchemyScenes.mine(player(server)));
			context.waitTicks(60);
			picture(context, "alchemy-earthsight");

			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			context.runOnClient(client -> client.gui.screen().onClose());
			context.runOnClient(client -> AlchemyScreen.openNotes());
			context.waitForScreen(AlchemyScreen.class);
			context.runOnClient(client -> client.gui.screen().onClose());
		}
	}

	private static void page(ClientGameTestContext context, AlchemyScreen.Page page, String item, int essence, String name) {
		context.runOnClient(client -> screen(client).openForTest(page, item, essence));
		context.waitTicks(3);
		picture(context, name);
	}

	private static void act(ClientGameTestContext context, Deed deed, int number) {
		context.runOnClient(client -> screen(client).actForTest(deed, number));
		context.waitTicks(3);
	}

	private static AlchemyScreen screen(net.minecraft.client.Minecraft client) { return (AlchemyScreen) client.gui.screen(); }

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static void picture(ClientGameTestContext context, String name) { context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()); }
}
