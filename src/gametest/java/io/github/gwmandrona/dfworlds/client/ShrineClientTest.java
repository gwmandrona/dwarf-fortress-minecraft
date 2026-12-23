package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.faith.Devotion;
import io.github.gwmandrona.dfworlds.faith.Domain;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.faith.Temples;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.story.TownPlan;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Visits a temple and a small shrine of the sample world in a real client, and takes pictures. */
public class ShrineClientTest implements FabricClientGameTest {
	/** Ashenlantern has a temple. Goldenwood, a town without one, has a shrine. */
	private static final int TEMPLE_TOWN = 5, SHRINE_TOWN = 6;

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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 2000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "item replace entity @p weapon.mainhand with minecraft:wheat 40"}) {
				game.getServer().runCommand(command);
			}
			int god = game.getServer().computeOnServer(server -> step(server, SHRINE_TOWN, 5));
			context.waitTicks(100);
			picture(context, "shrine");
			game.getServer().computeOnServer(server -> step(server, TEMPLE_TOWN, 7));
			context.waitTicks(100);
			picture(context, "temple");
			game.getServer().computeOnServer(server -> step(server, TEMPLE_TOWN, 2));
			context.waitTicks(20);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(ShrineScreen.class);
			context.waitTicks(3);
			picture(context, "shrine-first-visit");
			context.getInput().pressKey(InputConstants.KEY_1);
			context.waitTicks(10);
			picture(context, "shrine-prayed");
			context.getInput().pressKey(InputConstants.KEY_2);
			context.waitTicks(10);
			picture(context, "shrine-offered");
			int favor = game.getServer().computeOnServer(server -> Faith.of(player(server), templeGod(server)).favor());
			check(favor == 15, "favor after a prayer and 40 wheat: " + favor);
			// Nothing is held any more, so asking about offerings is second.
			context.getInput().pressKey(InputConstants.KEY_2);
			context.waitTicks(10);
			picture(context, "shrine-asked");
			game.getServer().runOnServer(server -> Faith.set(player(server), templeGod(server), new Devotion(-30, -1, -1, 0, -1, false, 100)));
			context.getInput().pressKey(InputConstants.KEY_1);
			context.waitTicks(10);
			picture(context, "shrine-cursed");
			check(game.getServer().computeOnServer(server -> Faith.of(player(server), templeGod(server)).isAngry()), "one prayer was enough");
			// Whatever a god says, the actions below must have room.
			context.runOnClient(client -> {
				for (Domain domain : Domain.values()) {
					String longest = "You were warned. Someone with a long name has cursed you. " + domain.curseWords()
						+ " An offering at one of its altars may make amends.";
					check(client.font.split(Component.literal(longest), Look.WIDTH - 82).size() <= 4, domain + " says too much");
				}
			});
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			context.waitTicks(20);
			// The tab for places and history.
			int left = 1920 / 4 / 2 - Look.WIDTH / 2, top = (1080 / 4 - Look.HEIGHT - Look.TAB + 4) / 2 + Look.TAB - 4;
			context.getInput().setCursorPos((left + 10 + JournalScreen.Tab.HISTORY.ordinal() * (Look.TAB + 2) + 14) * 4, (top - 10) * 4);
			context.waitTicks(2);
			context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
			context.waitTicks(5);
			picture(context, "shrine-journal");
			check(god >= 0, "the shrine belongs to nobody");
		}
	}

	private static StoryLevel.PlacedPlot temple(MinecraftServer server, int site) {
		StoryLevel story = StoryModule.storyOf(player(server).level()).orElseThrow();
		return story.plotsOf(site).stream().filter(p -> p.plot().use() == TownPlan.Use.TEMPLE).findFirst().orElseThrow();
	}

	private static int templeGod(MinecraftServer server) {
		return temple(server, TEMPLE_TOWN).plot().ownerId();
	}

	/** Puts the player in front of an altar and returns whose it is. */
	private static int step(MinecraftServer server, int site, int distance) {
		BlockPos altar = Temples.altarOf(temple(server, site));
		ServerPlayer player = player(server);
		player.teleportTo(player.level(), altar.getX() + 0.5, altar.getY(), altar.getZ() + 0.5 + distance, Set.of(), 180, distance < 3 ? 25 : 8, true);
		return temple(server, site).plot().ownerId();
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
