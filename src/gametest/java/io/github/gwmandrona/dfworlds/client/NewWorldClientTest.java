package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.genesis.WorldFile;
import io.github.gwmandrona.dfworlds.model.Site;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;

/** Has the mod make a world, plays in it, and comes back the next day. */
public class NewWorldClientTest implements FabricClientGameTest {
	private static final String WORLD = ExportLibrary.newName(2026);
	/** Another than usual, because the test of the first start opens a game by its name. */
	private static final String NAME = "Seed 2026";

	@Override
	public void runTest(ClientGameTestContext context) {
		DfWorldsMod.startIn(null);
		try {
			play(context);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} finally {
			DfWorldsMod.startIn(ExportLibrary.SAMPLE);
		}
	}

	private static void play(ClientGameTestContext context) throws IOException {
		context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
		context.waitForScreen(TitleScreen.class);
		context.clickScreenButton("menu.singleplayer");
		context.waitFor(client -> client.gui.screen() instanceof CreateWorldScreen || client.gui.screen() instanceof SelectWorldScreen);
		if (context.computeOnClient(client -> client.gui.screen() instanceof SelectWorldScreen)) {
			context.clickScreenButton("selectWorld.create");
			context.waitForScreen(CreateWorldScreen.class);
		}
		context.runOnClient(client -> ((TabNavigationBar) client.gui.screen().children().stream()
			.filter(TabNavigationBar.class::isInstance).findFirst().orElseThrow()).selectTab(1, false));
		context.waitTicks(5);
		context.clickScreenButton("selectWorld.dfworlds.pick");
		FirstStartClientTest.waitUntilRead(context);
		FirstStartClientTest.click(context, 60, 32);
		context.waitTicks(2);
		picture(context, "new-world-making");
		FirstStartClientTest.waitUntilRead(context);
		picture(context, "new-world-random");
		// Another one, and then one by its number.
		FirstStartClientTest.click(context, 260, 164);
		context.waitTicks(3);
		FirstStartClientTest.waitUntilRead(context);
		context.runOnClient(client -> client.gui.screen().children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow().setValue("2026"));
		context.waitTicks(20);
		FirstStartClientTest.waitUntilRead(context);
		picture(context, "new-world-number");
		FirstStartClientTest.click(context, 230, 184);
		context.waitForScreen(CreateWorldScreen.class);
		check(FirstStartClientTest.export(context).equals(WORLD), "the new world is " + FirstStartClientTest.export(context));
		context.runOnClient(client -> ((CreateWorldScreen) client.gui.screen()).getUiState().setAllowCommands(true));
		context.runOnClient(client -> ((CreateWorldScreen) client.gui.screen()).getUiState().setName(NAME));

		context.clickScreenButton("selectWorld.create");
		context.waitFor(client -> client.level != null && client.gui.screen() instanceof EmbarkScreen, 2400);
		picture(context, "new-world-embark");
		EmbarkClientTest.skipWithGuide(context);
		Path file = context.computeOnClient(client -> client.getSingleplayerServer().getWorldPath(LevelResource.ROOT)).resolve("dfworlds-world.bin");
		check(WorldFile.nameOf(file).equals(WORLD), "the game keeps another world: " + WorldFile.nameOf(file));
		command(context, "gamemode spectator @a");
		command(context, "time set 2000");
		for (String type : new String[] {"town", "fortress", "forest retreat", "dark fortress"}) {
			see(context, type, 60, 38);
			picture(context, "new-world-" + type.replace(' ', '-'));
		}
		FirstStartClientTest.leave(context);

		FirstStartClientTest.open(context, NAME);
		context.waitFor(client -> client.level != null && client.gui.screen() == null, 2400);
		context.waitTicks(20);
		FirstStartClientTest.leave(context);
		check(Files.isRegularFile(file), "the world's file is gone");
	}

	/** Goes to the first place of this type, and looks at its middle from the south. */
	private static void see(ClientGameTestContext context, String type, int far, int high) {
		String to = context.computeOnClient(client -> {
			ExportTerrain export = ExportTerrain.of(client.getSingleplayerServer().overworld()).orElseThrow();
			Site site = export.world().sites().stream().filter(s -> s.type().equals(type) && s.ownerId() >= 0).findFirst().orElseThrow();
			int[] middle = export.terrain().centreOf(site.coord());
			int ground = export.terrain().column(middle[0], middle[1]).groundY();
			return "%d %d %d facing %d %d %d".formatted(middle[0], ground + high, middle[1] + far, middle[0], ground + 3, middle[1]);
		});
		command(context, "tp @a " + to);
		context.waitTicks(300);
	}

	private static void command(ClientGameTestContext context, String command) {
		context.runOnClient(client -> {
			IntegratedServer server = client.getSingleplayerServer();
			server.execute(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command));
		});
		context.waitTicks(3);
	}

	private static void picture(ClientGameTestContext context, String name) { context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix()); }

	private static void check(boolean fine, String problem) {
		if (!fine) throw new AssertionError(problem);
	}
}
