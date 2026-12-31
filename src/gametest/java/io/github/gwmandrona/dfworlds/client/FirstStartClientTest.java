package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.DfWorldsMod;
import io.github.gwmandrona.dfworlds.export.ExportLibrary;
import io.github.gwmandrona.dfworlds.terrain.DfChunkGenerator;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.network.chat.Component;

/** Plays the first minutes of someone who has only just installed the mod, with nothing but clicks. */
public class FirstStartClientTest implements FabricClientGameTest {
	private static final int SCALE = 4;

	@Override
	public void runTest(ClientGameTestContext context) {
		// The other tests play in the sample, but a stranger does not.
		DfWorldsMod.startIn(null);
		try {
			play(context);
		} finally {
			DfWorldsMod.startIn(ExportLibrary.SAMPLE);
		}
	}

	private static void play(ClientGameTestContext context) {
		context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
		Path folder = DfWorldsMod.library().folder();
		Path shared = folder.resolve("From a friend.zip"), partial = folder.resolve("Half an export");
		try {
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
			picture(context, "first-start-create");
			check(ExportLibrary.isNew(export(context)), "a new game is not in a new world, but in " + export(context));

			context.clickScreenButton("selectWorld.dfworlds.pick");
			waitUntilRead(context);
			picture(context, "first-start-pick");
			int builtIn = DfWorldsMod.library().listings().size();
			row(context, builtIn);
			picture(context, "first-start-help");
			pack(shared, "region1-00140-01-01", "-legends.xml", "-legends_plus.xml", "-world_map.csv");
			// The page looks into the folder every two seconds.
			context.waitTicks(50);
			row(context, 0);
			waitUntilRead(context);
			picture(context, "first-start-own");
			click(context, 230, 184);
			context.waitForScreen(CreateWorldScreen.class);
			check(export(context).equals("From a friend"), "the choice did not reach the new world, which is " + export(context));

			// The page opens on the last choice, and explains what is wrong with a world.
			Files.createDirectories(partial);
			copy("-legends.xml", partial.resolve("region9-00140-01-01-legends.xml"));
			context.clickScreenButton("selectWorld.dfworlds.pick");
			waitUntilRead(context);
			row(context, DfWorldsMod.library().names().indexOf("Half an export"));
			context.waitTicks(20);
			picture(context, "first-start-partial");
			click(context, 230, 184);
			context.waitForScreen(CreateWorldScreen.class);
			check(export(context).equals("From a friend"), "leaving the page changed the world");

			// No warning may come between this click and the game.
			context.clickScreenButton("selectWorld.create");
			context.waitFor(client -> client.level != null && client.gui.screen() instanceof EmbarkScreen, 2400);
			EmbarkClientTest.skipWithGuide(context);
			leave(context);

			// Nor when they come back the next day.
			open(context, "New World");
			context.waitFor(client -> client.level != null && client.gui.screen() == null, 2400);
			context.waitTicks(20);
			leave(context);

			Files.delete(shared);
			open(context, "New World");
			context.waitForScreen(AlertScreen.class);
			context.waitTicks(5);
			picture(context, "first-start-gone");
			context.clickScreenButton("gui.back");
			context.waitFor(client -> client.gui.screen() instanceof SelectWorldScreen);
			context.setScreen(TitleScreen::new);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} finally {
			delete(shared);
			delete(partial.resolve("region9-00140-01-01-legends.xml"));
			delete(partial);
		}
	}

	static void leave(ClientGameTestContext context) {
		// Minecraft's own button waits for the server, which cannot stop while the test holds it.
		context.runOnClient(client -> {
			client.level.disconnect(Component.translatable("menu.savingLevel"));
			client.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")), false);
		});
		context.waitFor(client -> client.level == null && client.getSingleplayerServer() == null, 1200);
		context.waitTicks(5);
		context.setScreen(TitleScreen::new);
	}

	/** Opens a saved game, as a double click on it does. */
	static void open(ClientGameTestContext context, String folder) {
		context.clickScreenButton("menu.singleplayer");
		context.waitForScreen(SelectWorldScreen.class);
		context.waitTicks(20);
		context.runOnClient(client -> client.createWorldOpenFlows().openWorld(folder, () -> client.gui.setScreen(new SelectWorldScreen(new TitleScreen()))));
	}

	static String export(ClientGameTestContext context) {
		return context.computeOnClient(client -> ((CreateWorldScreen) client.gui.screen()).getUiState().getSettings().selectedDimensions().overworld()
			instanceof DfChunkGenerator generator ? generator.exportName() : "none of the mod's");
	}

	static void waitUntilRead(ClientGameTestContext context) {
		context.waitForScreen(WorldPickScreen.class);
		context.waitFor(client -> ((WorldPickScreen) client.gui.screen()).isReady(), 1200);
		context.waitTicks(3);
	}

	/** Counted without the first row, which offers a new world. */
	private static void row(ClientGameTestContext context, int index) {
		click(context, 60, 32 + 21 * (index + 1));
	}

	/** Clicks a place on the slab. */
	static void click(ClientGameTestContext context, int x, int y) {
		int left = (1920 / SCALE - Look.WIDTH) / 2, top = (1080 / SCALE - Look.HEIGHT - Look.TAB + 4) / 2 + Look.TAB - 4;
		context.getInput().setCursorPos((left + x) * SCALE, (top + y) * SCALE);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(3);
	}

	private static void pack(Path zip, String prefix, String... endings) throws IOException {
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
			for (String ending : endings) {
				out.putNextEntry(new ZipEntry(prefix + ending));
				try (InputStream in = sample(ending)) {
					in.transferTo(out);
				}
				out.closeEntry();
			}
		}
	}

	private static void copy(String ending, Path to) throws IOException {
		try (InputStream in = sample(ending)) {
			Files.copy(in, to);
		}
	}

	private static InputStream sample(String ending) {
		return DfWorldsMod.class.getResourceAsStream("/dfworlds/sample/sample-00125-01-01" + ending);
	}

	private static void delete(Path file) {
		try {
			Files.deleteIfExists(file);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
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
