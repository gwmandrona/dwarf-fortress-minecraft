package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.fighting.FightingScenes;
import io.github.gwmandrona.dfworlds.fighting.Move;
import io.github.gwmandrona.dfworlds.fighting.Weapon;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Learns moves and uses them with the real keys, looks at the page and at signs, meets a master, and takes pictures. */
public class FightingClientTest implements FabricClientGameTest {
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
			onServer(game, FightingScenes::yard);
			// The chat has to be empty again.
			context.waitTicks(200);

			// Somebody who knows nothing sees nothing of it.
			context.runOnClient(client -> MovesClient.openPage());
			context.waitForScreen(MovesScreen.class);
			context.waitTicks(3);
			picture(context, "moves-page-empty");
			close(context);
			onServer(game, FightingScenes::pupil);
			context.waitTicks(10);
			page(context, false, Weapon.SWORD, false, "moves-page");
			page(context, true, Weapon.SWORD, false, "moves-styles");
			close(context);
			onServer(game, FightingScenes::learnAll);
			context.waitTicks(10);
			page(context, false, Weapon.HALBERD, false, "moves-page-halberd");
			page(context, false, Weapon.BOW, true, "moves-page-stances");
			page(context, false, Weapon.SHIELD, false, "moves-page-shield");
			close(context);

			onServer(game, player -> FightingScenes.hold(player, Weapon.SWORD));
			onServer(game, FightingScenes::crowd);
			onServer(game, player -> FightingScenes.focus(player, 2.4F));
			context.waitTicks(30);
			picture(context, "moves-focus");
			context.getInput().pressKey(InputConstants.KEY_V);
			context.waitTicks(2);
			picture(context, "moves-whirl");
			context.waitTicks(10);
			check(ask(game, FightingScenes::isCrowdHurt), "The whirl did not hurt all three");
			check(ask(game, player -> FightingScenes.focus(player) < 2), "It cost nothing");
			onServer(game, player -> FightingScenes.focus(player, 0.5F));
			context.waitTicks(3);
			context.getInput().pressKey(InputConstants.KEY_V);
			context.waitTicks(4);
			picture(context, "moves-no-focus");

			sign(context, game, Weapon.AXE, Move.CLEAVE, "moves-sign-heavy");
			sign(context, game, Weapon.SPEAR, Move.LUNGE, "moves-sign-rush");
			sign(context, game, Weapon.SWORD, Move.RIPOSTE, "moves-sign-waiting");

			onServer(game, FightingScenes::visitMaster);
			for (int i = 0; !ask(game, FightingScenes::bringMaster); i++) {
				check(i < 60, "The master did not come");
				context.waitTicks(20);
			}
			context.waitTicks(100);
			ask(game, FightingScenes::bringMaster);
			onServer(game, FightingScenes::rest);
			context.waitTicks(5);
			onServer(game, FightingScenes::talk);
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(10);
			picture(context, "moves-master-talk");
			close(context);
			onServer(game, FightingScenes::duel);
			for (int i = 0; !ask(game, FightingScenes::isFighting); i++) {
				check(i < 100, "The duel did not begin");
				context.waitTicks(1);
			}
			for (int i = 0; i < 4; i++) {
				context.waitTicks(18);
				onServer(game, FightingScenes::rest);
				picture(context, "moves-duel-" + i);
			}
		}
	}

	private static void sign(ClientGameTestContext context, TestSingleplayerContext game, Weapon weapon, Move move, String name) {
		onServer(game, player -> FightingScenes.sign(player, weapon, move));
		for (int i = 0; i < 10; i++) {
			context.waitTicks(1);
			check(ask(game, FightingScenes::winding), move + " came too soon");
		}
		context.waitTicks(1);
		picture(context, name);
		for (int i = 0; ask(game, FightingScenes::winding); i++) {
			check(i < 40, move + " never comes");
			context.waitTicks(1);
		}
		context.waitTicks(30);
	}

	private static void page(ClientGameTestContext context, boolean styles, Weapon weapon, boolean stances, String name) {
		if (!context.computeOnClient(client -> client.gui.screen() instanceof MovesScreen)) {
			context.runOnClient(client -> MovesClient.openPage());
			context.waitForScreen(MovesScreen.class);
		}
		context.runOnClient(client -> ((MovesScreen) client.gui.screen()).openForTest(styles, weapon, stances));
		context.waitTicks(3);
		picture(context, name);
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
	}

	private static boolean ask(TestSingleplayerContext game, Predicate<ServerPlayer> question) {
		return game.getServer().computeOnServer(server -> question.test(server.getPlayerList().getPlayers().getFirst()));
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
