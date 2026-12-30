package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.smithing.Addition;
import io.github.gwmandrona.dfworlds.smithing.AlloyScenes;
import io.github.gwmandrona.dfworlds.smithing.CruciblePayloads.Deed;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Looks at the new weapons, melts an alloy in a real client, and takes pictures. */
public class AlloyClientTest implements FabricClientGameTest {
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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 6000",
				"gamerule advance_time false", "gamerule spawn_mobs false"}) {
				game.getServer().runCommand(command);
			}
			// The chat has to be empty again.
			context.waitTicks(200);
			scene(context, game, AlloyScenes::armory, "alloys-weapons");
			for (String item : new String[] {"steel_greatsword", "steel_halberd", "steel_war_hammer", "steel_flail", "steel_dagger"}) {
				onServer(game, player -> AlloyScenes.hold(player, item));
				// Slow weapons take a while until they are up.
				context.waitTicks(40);
				picture(context, "alloys-hold-" + item.substring(6));
			}
			onServer(game, player -> AlloyScenes.hold(player, "platinum_greatsword"));
			onServer(game, AlloyScenes::turn);
			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(15);
			picture(context, "alloys-hold-from-outside");
			context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
			scene(context, game, AlloyScenes::alloys, "alloys-colors");
			scene(context, game, AlloyScenes::smithy, "alloys-smithy");

			onServer(game, AlloyScenes::study);
			context.waitTicks(10);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(CrucibleScreen.class);
			context.waitTicks(3);
			picture(context, "crucible-empty");
			for (int slot = 0; slot < 3; slot++) act(context, Deed.PUT, slot);
			// Zinc and steel at first, then the second one.
			check(context.computeOnClient(client -> screen(client).potForTest().things().stream().filter(stack -> !stack.isEmpty()).count()) == 3, "it did not take three metals");
			picture(context, "crucible-filled");
			act(context, Deed.MELT, 0);
			context.waitTicks(100);
			picture(context, "crucible-melting");
			context.waitFor(client -> !screen(client).potForTest().things().get(3).isEmpty());
			context.waitTicks(3);
			check(context.computeOnClient(client -> screen(client).potForTest().things().get(3).getHoverName().getString()).contains("wrought Steel"), "it is not an alloy of two that belong together");
			picture(context, "crucible-done");
			act(context, Deed.TAKE_OUT, 3);
			page(context, CrucibleScreen.Page.METALS, "crucible-notes-some");
			onServer(game, AlloyScenes::learnAll);
			context.waitTicks(5);
			page(context, CrucibleScreen.Page.METALS, "crucible-notes");
			page(context, CrucibleScreen.Page.MADE, "crucible-made");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);

			onServer(game, AlloyScenes::heirloom);
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitForScreen(InventoryScreen.class);
			for (int i = 0; i < 4; i++) {
				int slot = i;
				double[] at = context.computeOnClient(client -> new double[] {(client.gui.screen().width - 176) / 2 + 16 + slot * 18, (client.gui.screen().height - 166) / 2 + 92,
					client.getWindow().getGuiScale()});
				context.getInput().setCursorPos(at[0] * at[2], at[1] * at[2]);
				context.waitTicks(5);
				picture(context, "alloys-tooltip-" + i);
			}
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		}
	}

	private static void scene(ClientGameTestContext context, TestSingleplayerContext game, Consumer<ServerPlayer> scene, String name) {
		onServer(game, scene);
		context.waitTicks(60);
		context.runOnClient(client -> client.gui.hud.toggle());
		context.waitTicks(5);
		picture(context, name);
		context.runOnClient(client -> client.gui.hud.toggle());
	}

	private static void page(ClientGameTestContext context, CrucibleScreen.Page page, String name) {
		context.runOnClient(client -> screen(client).openForTest(page, Addition.ZINC));
		context.waitTicks(3);
		picture(context, name);
	}

	private static void act(ClientGameTestContext context, Deed deed, int number) {
		context.runOnClient(client -> screen(client).actForTest(deed, number));
		context.waitTicks(5);
	}

	private static CrucibleScreen screen(Minecraft client) { return (CrucibleScreen) client.gui.screen(); }

	private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void check(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}

	private static void picture(ClientGameTestContext context, String name) { context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()); }
}
