package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.embark.Introduction;
import io.github.gwmandrona.dfworlds.guide.Guide;
import io.github.gwmandrona.dfworlds.guide.GuideBook;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Goes through the guide in a real client, by all ways that lead into it, and takes pictures of it. */
public class GuideClientTest implements FabricClientGameTest {
	/** What Minecraft picks for a window of 1920 x 1080. */
	private static final int SCALE = 4;
	private static final Set<String> PICTURED = Set.of("this-guide", "steel", "dungeons", "power", "coins", "keys");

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

			// Something new points to its page, which the key opens.
			game.getServer().runCommand("give @p dfworlds:mechanism");
			context.waitFor(client -> GuideKeys.done().contains("item dfworlds:mechanism"));
			// Another page may have been pointed out right before.
			context.waitFor(client -> page("mechanisms").equals(GuideKeys.hinted()), 1600);
			context.waitTicks(100);
			picture(context, "guide-hint");
			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitForScreen(GuideScreen.class);
			String mechanism = Guide.book().byThing().get("dfworlds:mechanism").title();
			check(shown(context).equals(mechanism), "the hint led to " + shown(context));
			close(context);

			open(context);
			choose(context, GuideScreen.Tab.WALKTHROUGH);
			picture(context, "guide-walkthrough");
			choose(context, GuideScreen.Tab.PAGES);
			picture(context, "guide-first");
			everyPage(context);

			// The search also goes by what is on the pages, and Enter opens the best.
			context.runOnClient(client -> screen(client).type("steel"));
			context.waitTicks(2);
			picture(context, "guide-search");
			List<String> found = context.computeOnClient(client -> screen(client).listed());
			check(!found.isEmpty() && found.size() < Guide.book().pages().count(), "searching for steel finds " + found);
			context.runOnClient(client -> screen(client).type("xyzzy"));
			check(context.computeOnClient(client -> screen(client).listed()).isEmpty(), "nonsense is found");
			context.runOnClient(client -> screen(client).type(""));

			// The page is still there after closing the book.
			context.runOnClient(client -> GuideScreen.open(page("rumors")));
			context.waitTicks(2);
			close(context);
			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitForScreen(GuideScreen.class);
			check(shown(context).equals(page("rumors").title()), "the book forgot the page and shows " + shown(context));
			context.getInput().pressKey(InputConstants.KEY_RIGHT);
			context.waitTicks(1);
			check(!shown(context).equals(page("rumors").title()), "the arrow keys do nothing");
			context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
			context.waitTicks(1);
			check(shown(context).equals(page("rumors").title()), "there is no way back from " + shown(context));
			choose(context, GuideScreen.Tab.NEW);
			picture(context, "guide-new");
			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitFor(client -> client.gui.screen() == null);

			// The key also works on whatever the mouse points at in an inventory.
			context.runOnClient(client -> GuideScreen.open(page("rumors")));
			context.waitTicks(1);
			close(context);
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitForScreen(InventoryScreen.class);
			int slot = context.computeOnClient(client -> client.player.getInventory().findSlotMatchingItem(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse("dfworlds:mechanism")))));
			check(slot >= 0 && slot < 9, "the mechanism is in slot " + slot);
			context.getInput().setCursorPos(((1920 / SCALE - 176) / 2 + 8 + slot * 18 + 8) * SCALE, ((1080 / SCALE - 166) / 2 + 142 + 8) * SCALE);
			context.waitTicks(2);
			context.getInput().pressKey(InputConstants.KEY_K);
			context.waitForScreen(GuideScreen.class);
			check(shown(context).equals(mechanism), "the item led to " + shown(context));
			close(context);

			context.runOnClient(client -> DfWorldsClient.openJournal(JournalScreen.Tab.FIRST_STEPS));
			context.waitForScreen(JournalScreen.class);
			context.waitTicks(10);
			picture(context, "guide-journal");
			// Once those steps are done, the page goes on with the walkthrough.
			context.runOnClient(client -> ((JournalScreen) client.gui.screen()).firstSteps().setIntroduction(
				new Introduction(List.of("You come from far away."), List.of(new Introduction.Step("Find a town", "East.", true)))));
			context.waitTicks(2);
			picture(context, "guide-journal-next");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);

			// The slab adapts to the window.
			context.runOnClient(client -> client.getWindow().setWindowed(1280, 720));
			context.waitTicks(5);
			context.runOnClient(client -> GuideScreen.open(page("power")));
			context.waitTicks(2);
			picture(context, "guide-small");
			close(context);
			context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
		}
	}

	/** Lays and draws each page once from top to bottom, with all of its recipes, and with nothing sealed. */
	private static void everyPage(ClientGameTestContext context) {
		context.runOnClient(client -> GuideScreen.open(page("dungeons")));
		context.waitTicks(1);
		picture(context, "guide-sealed");
		context.runOnClient(client -> HudOptions.toggleSeals());
		for (Guide.Page page : Guide.book().pages().toList()) {
			context.runOnClient(client -> GuideScreen.open(page));
			context.waitTicks(1);
			check(shown(context).equals(page.title()), page.id() + " does not open");
			if (PICTURED.contains(page.id())) {
				picture(context, "guide-page-" + page.id());
			}
			context.runOnClient(client -> client.gui.screen().mouseScrolled(client.getWindow().getGuiScaledWidth() - 60, 100, 0, -1));
			for (int i = 0; i < 40; i++) {
				context.runOnClient(client -> client.gui.screen().mouseScrolled(client.getWindow().getGuiScaledWidth() - 60, 100, 0, -1));
			}
			context.waitTicks(1);
			if (PICTURED.contains(page.id())) {
				picture(context, "guide-end-" + page.id());
			}
		}
		context.runOnClient(client -> HudOptions.toggleSeals());
	}

	private static Guide.Page page(String id) {
		return Guide.book().page(id).orElseThrow();
	}

	private static GuideScreen screen(Minecraft client) {
		return (GuideScreen) client.gui.screen();
	}

	private static String shown(ClientGameTestContext context) {
		return context.computeOnClient(client -> screen(client).shown());
	}

	private static void choose(ClientGameTestContext context, GuideScreen.Tab tab) {
		context.runOnClient(client -> screen(client).choose(tab));
		context.waitTicks(2);
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	private static void open(ClientGameTestContext context) {
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(GuideScreen.class);
		// Long enough for the server to open Minecraft's own book, which it must not.
		context.waitTicks(10);
		check(context.computeOnClient(client -> client.gui.screen() instanceof GuideScreen), "something else opened as well");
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
