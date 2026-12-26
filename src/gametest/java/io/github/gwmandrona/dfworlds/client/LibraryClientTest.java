package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.archive.Leaf;
import io.github.gwmandrona.dfworlds.archive.Ref;
import io.github.gwmandrona.dfworlds.archive.Shelf;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;

/** Looks through the legends in a real client: lists, a search, links, the way back and the way to the map. Takes pictures. */
public class LibraryClientTest implements FabricClientGameTest {
	/** Goldenwood. */
	private static final int TOWN = 6;
	private static final int SCALE = 4;
	/** Where the page begins, and its bottom row of buttons. */
	private static final int PAGE_X = 132, BUTTONS_Y = 184;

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
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false"}) {
				game.getServer().runCommand(command);
			}
			int[] town = game.getServer().computeOnServer(server -> {
				StoryLevel story = StoryModule.storyOf(server.overworld()).orElseThrow();
				StoryLevel.PlacedSite place = story.place(TOWN).orElseThrow();
				int x = place.centerX() + 4, z = place.centerZ() + place.plan().radius() + 11;
				return new int[] {x, story.ground().at(x, z) + 1, z};
			});
			game.getServer().runCommand("tp @p " + town[0] + " " + town[1] + " " + town[2] + " 205 8");
			context.waitTicks(200);
			context.getInput().pressKey(InputConstants.KEY_B);
			context.waitForScreen(LibraryScreen.class);
			loaded(context);
			picture(context, "legends-people");
			for (Shelf shelf : Shelf.values()) {
				click(context, 10 + 14 + shelf.ordinal() * (Look.TAB + 2), -14);
				context.waitTicks(10);
				click(context, 40, 40);
				loaded(context);
				picture(context, "legends-" + shelf.name().toLowerCase(java.util.Locale.ROOT));
			}

			click(context, 10 + 14 + Shelf.BEASTS.ordinal() * (Look.TAB + 2), -14);
			click(context, 40, 18);
			context.getInput().typeChars("dragon");
			context.waitTicks(20);
			check(context, open -> !open.entries().isEmpty() && open.entries().stream().allMatch(e -> (e.name() + e.detail()).toLowerCase(java.util.Locale.ROOT).contains("dragon")), "the search found something else");
			click(context, 40, 40);
			loaded(context);
			picture(context, "legends-search");
			Leaf dragon = shown(context);

			// Any link on the page will do.
			Ref next = follow(context, dragon.ref());
			loaded(context);
			picture(context, "legends-followed");
			check(context, open -> open.shown().ref().equals(next), "the link leads somewhere else");
			context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
			loaded(context);
			check(context, open -> open.shown().ref().equals(dragon.ref()), "there is no way back");
			context.getInput().setCursorPos((960 / SCALE + 60) * SCALE, 540);
			context.getInput().scroll(-3);
			context.waitTicks(3);
			picture(context, "legends-scrolled");

			// The key closes it, and it opens where it was.
			context.getInput().pressKey(InputConstants.KEY_B);
			context.waitFor(client -> client.gui.screen() == null);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			context.waitTicks(5);
			InterfaceClientTest.openTab(context, JournalScreen.Tab.HISTORY);
			context.waitTicks(5);
			picture(context, "legends-journal");
			click(context, 230, BUTTONS_Y);
			context.waitForScreen(LibraryScreen.class);
			loaded(context);
			picture(context, "legends-place");
			if (shown(context).ref().kind() == Ref.Kind.SITE) {
				click(context, 270, BUTTONS_Y);
				context.waitForScreen(JournalScreen.class);
				context.waitTicks(40);
				picture(context, "legends-map");
				context.getInput().pressKey(InputConstants.KEY_ESCAPE);
				context.waitFor(client -> client.gui.screen() == null);
			} else {
				throw new IllegalStateException("the journal knows no place");
			}

			game.getServer().runCommand("gamerule dfworlds:open_legends false");
			context.getInput().pressKey(InputConstants.KEY_B);
			context.waitForScreen(LibraryScreen.class);
			loaded(context);
			picture(context, "legends-closed");
		}
	}

	private static Ref follow(ClientGameTestContext context, Ref from) {
		for (int y = 40; y < BUTTONS_Y - 10; y += 9) {
			for (int x = PAGE_X + 10; x < 300; x += 20) {
				click(context, x, y);
				Leaf now = shown(context);
				if (now == null || !now.ref().equals(from)) {
					loaded(context);
					return shown(context).ref();
				}
			}
		}
		throw new IllegalStateException("there is no link on the page");
	}

	private static Leaf shown(ClientGameTestContext context) {
		return context.computeOnClient(client -> ((LibraryScreen) client.gui.screen()).shown());
	}

	private static void loaded(ClientGameTestContext context) {
		context.waitFor(client -> client.gui.screen() instanceof LibraryScreen open && open.shown() != null);
		context.waitTicks(3);
	}

	private static void check(ClientGameTestContext context, java.util.function.Predicate<LibraryScreen> condition, String problem) {
		if (!context.computeOnClient(client -> condition.test((LibraryScreen) client.gui.screen()))) {
			throw new IllegalStateException(problem);
		}
	}

	/** @param x from the left edge of the slab */
	private static void click(ClientGameTestContext context, int x, int y) {
		int left = (1920 / SCALE - Look.WIDTH) / 2, top = (1080 / SCALE - Look.HEIGHT - Look.TAB + 4) / 2 + Look.TAB - 4;
		context.getInput().setCursorPos((left + x) * SCALE, (top + y) * SCALE);
		context.waitTicks(1);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(2);
	}

	private static void picture(ClientGameTestContext context, String name) {
		// So that no tip covers the page.
		context.getInput().setCursorPos(4, 4);
		context.waitTicks(2);
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
