package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.settings.Setting;
import io.github.gwmandrona.dfworlds.settings.WorldSettings;
import java.util.List;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;

/** Changes the world's settings in a real client, in a survival world without cheats, and takes pictures. */
public class SettingsClientTest implements FabricClientGameTest {
	private static final int ROW = SettingsPage.ROW;

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
			settings.setAllowCommands(false);
		}).create()) {
			EmbarkClientTest.skipWithGuide(context);
			// The other tests keep traders off the roads, and villains and beasts quiet.
			game.getServer().runOnServer(server -> {
				WorldSettings.set(server.overworld().getGameRules(), Setting.CARAVANS, 1, server);
				WorldSettings.set(server.overworld().getGameRules(), Setting.VILLAINS, Setting.VILLAINS.usual(), server);
				WorldSettings.set(server.overworld().getGameRules(), Setting.PROWLERS, Setting.PROWLERS.usual(), server);
				WorldSettings.set(server.overworld().getGameRules(), Setting.NIGHT_CREATURES, Setting.NIGHT_CREATURES.usual(), server);
				WorldSettings.set(server.overworld().getGameRules(), Setting.CULTS, Setting.CULTS.usual(), server);
				WorldSettings.set(server.overworld().getGameRules(), Setting.CURSED_LANDS, Setting.CURSED_LANDS.usual(), server);
				WorldSettings.set(server.overworld().getGameRules(), Setting.PIRATES, Setting.PIRATES.usual(), server);
				WorldSettings.set(server.overworld().getGameRules(), Setting.DOOM, Setting.DOOM.usual(), server);
				WorldSettings.set(server.overworld().getGameRules(), Setting.NIGHT_HUNTERS, Setting.NIGHT_HUNTERS.usual(), server);
			});
			context.waitTicks(60);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			InterfaceClientTest.openTab(context, JournalScreen.Tab.SETTINGS);
			context.waitTicks(10);
			picture(context, "settings");

			step(context, 0, 0, false);
			expect(context, game, Setting.DEMONS, 1);
			expect(context, game, Setting.RAIDS, 1);
			step(context, 0, 1, true);
			step(context, 0, 1, true);
			expect(context, game, Setting.RAIDS, 3);
			step(context, 0, 5, false);
			expect(context, game, Setting.VAMPIRES, 0);
			// One click too many does no harm.
			step(context, 0, 5, false);
			step(context, 1, 0, false);
			expect(context, game, Setting.SEASON, 2);
			context.getInput().setCursorPos(4 * (left() + 40), 4 * (top() + ROW + 6));
			context.waitTicks(3);
			picture(context, "settings-changed");
			// Down to the end of the list. The page about wounds shows up beside the others.
			context.getInput().setCursorPos(4 * (left() + 40), 4 * (top() + 40));
			for (int i = 0; i < 15; i++) {
				context.getInput().scroll(-1);
				context.waitTick();
			}
			// Nine rows fit, and the last setting is in the last one.
			List<Setting> dangers = Stream.of(Setting.values()).filter(setting -> setting.group() == Setting.Group.DANGERS).toList();
			step(context, 0, 9 - dangers.size() + dangers.indexOf(Setting.INJURIES), true);
			expect(context, game, Setting.INJURIES, 1);
			context.waitTicks(30);
			picture(context, "settings-injuries");
			context.runOnClient(client -> client.gui.setScreen(null));
		}
	}

	/** The interface is drawn at four times its size, so a full screen is 480 by 270. */
	private static int left() { return (480 - Look.WIDTH) / 2 + StoneScreen.MARGIN; }

	private static int top() { return (270 - Look.HEIGHT - Look.TAB + 4) / 2 + Look.TAB - 4 + StoneScreen.MARGIN + 17; }

	/** Clicks one of the two arrows of a setting. */
	private static void step(ClientGameTestContext context, int column, int row, boolean more) {
		int x = column == 0 ? left() + StoneScreen.PAGE : left() + Look.WIDTH - 2 * StoneScreen.MARGIN;
		context.getInput().setCursorPos(4 * (x - (more ? 3 : 49)), 4 * (top() + row * ROW + 6));
		context.waitTick();
		context.getInput().pressMouse(0);
		context.waitTicks(10);
	}

	private static void expect(ClientGameTestContext context, TestSingleplayerContext game, Setting setting, int choice) {
		int now = game.getServer().computeOnServer(server -> WorldSettings.get(server.overworld().getGameRules(), setting));
		if (now != choice) throw new AssertionError(setting + " is " + now + ", not " + choice);
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
