package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.civic.CivicScenes;
import io.github.gwmandrona.dfworlds.sound.HornCall;
import io.github.gwmandrona.dfworlds.sound.SoundModule;
import io.github.gwmandrona.dfworlds.sound.Surroundings;
import io.github.gwmandrona.dfworlds.story.ArmyScenes;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * Listens to a tavern, a horn, a camp and a battle in a real client. A machine without speakers needs a sound driver that does nothing:
 * run this with ALSOFT_DRIVERS=null. Without any, only the screen is checked.
 */
public class SoundClientTest implements FabricClientGameTest {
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
			for (String command : new String[] {"gamerule send_command_feedback false", "difficulty peaceful", "gamerule advance_time false", "gamerule spawn_mobs false", "time set 12500"}) {
				game.getServer().runCommand(command);
			}
			context.runOnClient(client -> client.options.showSubtitles().set(true));
			boolean speakers = context.computeOnClient(client -> !client.getSoundManager().getAvailableSoundDevices().isEmpty());
			game.getServer().runOnServer(server -> CivicScenes.waitOutside(player(server)));
			for (int i = 0; !game.getServer().computeOnServer(server -> CivicScenes.hasPerformer(player(server))); i++) {
				check(i < 60, "nobody performs here");
				context.waitTicks(10);
			}
			game.getServer().runOnServer(server -> CivicScenes.enterTavern(player(server)));
			if (speakers) {
				hear(context, "tavern");
				hear(context, "song");
				context.waitTicks(200);
				check(heard(context, "song"), "the song broke off");
			}
			game.getServer().runOnServer(server -> SoundModule.horn(player(server).level(), player(server).blockPosition().offset(30, 0, 0), new Surroundings.Band("GOBLIN", 3), HornCall.ATTACK));
			if (speakers) {
				hear(context, "horn");
				context.takeScreenshot(TestScreenshotOptions.of("sound-tavern").disableCounterPrefix());
			}

			context.getInput().pressKey(InputConstants.KEY_H);
			context.waitForScreen(HudScreen.class);
			context.waitTicks(3);
			context.takeScreenshot(TestScreenshotOptions.of("sound-hud-page").disableCounterPrefix());
			context.runOnClient(client -> client.gui.setScreen(new SoundScreen()));
			context.waitTicks(3);
			context.takeScreenshot(TestScreenshotOptions.of("sound-page").disableCounterPrefix());
			int[] name = context.computeOnClient(client -> new int[] {((SoundScreen) client.gui.screen()).left + 30, ((SoundScreen) client.gui.screen()).top + StoneScreen.MARGIN + 25});
			double scale = context.computeOnClient(client -> (double) client.getWindow().getGuiScale());
			context.getInput().setCursorPos(name[0] * scale, name[1] * scale);
			context.getInput().pressMouse(0);
			context.waitTicks(3);
			check(context.computeOnClient(client -> SoundOptions.step(SoundOptions.Group.SONGS)) == 0, "the songs are still on");
			context.takeScreenshot(TestScreenshotOptions.of("sound-page-off").disableCounterPrefix());
			context.getInput().pressMouse(0);
			context.waitTicks(3);
			check(context.computeOnClient(client -> SoundOptions.step(SoundOptions.Group.SONGS)) == SoundOptions.LOUDEST, "the songs stay off");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);

			game.getServer().runCommand("difficulty easy");
			game.getServer().runOnServer(server -> ArmyScenes.onTheRoad(player(server), false));
			waitFor(context, game, level -> ArmyScenes.captain(level) != null, "no army comes");
			game.getServer().runOnServer(server -> ArmyScenes.camp(player(server).level()));
			waitFor(context, game, level -> ArmyScenes.captain(level) != null && ArmyScenes.hasCamp(level), "they have no camp");
			game.getServer().runOnServer(server -> ArmyScenes.watch(player(server), 8, 6, 2));
			if (speakers) {
				hear(context, "song");
			}
			game.getServer().runOnServer(server -> ArmyScenes.onTheRoad(player(server), true));
			waitFor(context, game, ArmyScenes::isInBattle, "nobody fights");
			if (speakers) {
				hear(context, "horn");
				hear(context, "drums");
			}

			// Far from any town, all of it ends.
			game.getServer().runCommand("tp @p 3000 200 3000");
			context.waitTicks(160);
			check(!heard(context, "tavern") && !heard(context, "song") && !heard(context, "drums"), "still heard far away: " + context.computeOnClient(client -> Sounds.heard()));
		}
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, Predicate<ServerLevel> condition, String otherwise) {
		for (int i = 0; !game.getServer().computeOnServer(server -> condition.test(player(server).level())); i++) {
			check(i < 120, otherwise);
			context.waitTicks(10);
		}
	}

	private static boolean heard(ClientGameTestContext context, String name) {
		return context.computeOnClient(client -> Sounds.heard().contains(name));
	}

	/** Making a sound takes a few seconds, on a thread that does not wait for ticks. */
	private static void hear(ClientGameTestContext context, String name) {
		for (int i = 0; !heard(context, name); i++) {
			check(i < 100, "never heard: " + name);
			context.waitTicks(10);
		}
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}
}
