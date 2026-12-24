package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.guide.Guide;
import io.github.gwmandrona.dfworlds.guide.GuideBook;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;

/** Reads the guide from the first page to the last in a real client, and takes pictures of it. */
public class GuideClientTest implements FabricClientGameTest {
	/** What Minecraft picks for a window of 1920 x 1080. */
	private static final int SCALE = 4;

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skipWithGuide(context);
			game.getServer().runCommand("time set 2000");
			context.waitTicks(60);
			check(context.computeOnClient(client -> GuideBook.isGuide(client.player.getMainHandItem())), "a new character does not hold the guide");
			picture(context, "guide-in-hand");
			open(context);
			picture(context, "guide-first");
			for (int chapter = 1; chapter < Guide.book().chapters().size(); chapter++) {
				click(context, 10 + chapter * (Look.TAB + 2) + Look.TAB / 2, -10);
				picture(context, "guide-chapter-" + chapter);
			}
			// Back to the third topic of the second chapter, which is still there after closing the book.
			click(context, 10 + Look.TAB + 2 + Look.TAB / 2, -10);
			click(context, 40, 12 + 19 + 2 * 16 + 4);
			String shown = context.computeOnClient(client -> ((GuideScreen) client.gui.screen()).shown());
			check(shown.startsWith(Guide.book().chapters().get(1).topics().get(2).title()), "the wrong topic is open: " + shown);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);
			open(context);
			check(shown.equals(context.computeOnClient(client -> ((GuideScreen) client.gui.screen()).shown())), "the book forgot the page");
			// The arrows lead through the whole book, and no further.
			String before = "";
			while (!shown.equals(before)) {
				before = shown;
				context.getInput().pressKey(InputConstants.KEY_LEFT);
				shown = context.computeOnClient(client -> ((GuideScreen) client.gui.screen()).shown());
			}
			check(shown.startsWith(Guide.book().chapters().getFirst().topics().getFirst().title()), "the book starts with " + shown);
			int pages = 0;
			before = "";
			while (!shown.equals(before)) {
				before = shown;
				pages++;
				context.getInput().pressKey(InputConstants.KEY_RIGHT);
				shown = context.computeOnClient(client -> ((GuideScreen) client.gui.screen()).shown());
			}
			check(shown.startsWith(Guide.book().chapters().getLast().topics().getLast().title()), "the book ends with " + shown);
			check(pages >= Guide.book().chapters().stream().mapToInt(chapter -> chapter.topics().size()).sum(), "only " + pages + " pages");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);
		}
	}

	private static void open(ClientGameTestContext context) {
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(GuideScreen.class);
		// Long enough for the server to open Minecraft's own book, which it must not.
		context.waitTicks(10);
		check(context.computeOnClient(client -> client.gui.screen() instanceof GuideScreen), "something else opened as well");
	}

	private static void click(ClientGameTestContext context, int x, int y) {
		int left = (1920 / SCALE - Look.WIDTH) / 2, top = (1080 / SCALE - Look.HEIGHT - Look.TAB + 4) / 2 + Look.TAB - 4;
		context.getInput().setCursorPos((left + x) * SCALE, (top + y) * SCALE);
		context.waitTicks(2);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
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
