package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.creature.PlayerSkills;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.embark.EmbarkPayloads;
import io.github.gwmandrona.dfworlds.embark.Good;
import io.github.gwmandrona.dfworlds.embark.Introduction;
import io.github.gwmandrona.dfworlds.embark.Loadout;
import io.github.gwmandrona.dfworlds.embark.Narrator;
import io.github.gwmandrona.dfworlds.embark.Origins;
import io.github.gwmandrona.dfworlds.embark.Peoples;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.Items;

/** Makes a new character in a real client, in a new world made from the sample export, and takes pictures of it. */
public class EmbarkClientTest implements FabricClientGameTest {
	private static final int HUMANS = 1;
	/** Goldenwood, the second town in the list. */
	private static final int HOME = 6;
	/** What Minecraft picks for a window of 1920 x 1080. */
	private static final int SCALE = 4;

	/** For other tests: starts as an outsider with nothing, which is how every world began before there was a choice. */
	static void skip(ClientGameTestContext context) {
		skipWithGuide(context);
		context.runOnClient(client -> client.player.connection.sendCommand("clear"));
		context.waitFor(client -> client.player.getInventory().isEmpty());
	}

	/** The same, but the guide that everyone gets stays in the player's hand. */
	static void skipWithGuide(ClientGameTestContext context) {
		context.waitForScreen(EmbarkScreen.class);
		context.runOnClient(client -> ClientPlayNetworking.send(new EmbarkPayloads.SetOut(-1, Loadout.EMPTY, "")));
		context.waitForScreen(JournalScreen.class);
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.getWindow().setWindowed(1920, 1080));
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
			settings.setAllowCommands(true);
		}).create()) {
			context.waitForScreen(EmbarkScreen.class);
			game.getServer().runCommand("time set 2000");
			context.waitTicks(100);
			picture(context, "embark-welcome");
			click(context, 80, 184, InputConstants.MOUSE_BUTTON_LEFT);
			picture(context, "embark-people");
			context.runOnClient(client -> {
				for (Good good : Good.values()) {
					check(client.font.split(Component.literal(good.about()), StoneScreen.PAGE).size() <= 2, good + " does not fit below the goods");
				}
			});
			// Escape leads to the menu, and the menu leads back.
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(PauseScreen.class);
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitForScreen(EmbarkScreen.class);

			click(context, 60, 32, InputConstants.MOUSE_BUTTON_LEFT);
			tab(context, 1);
			click(context, 60, 53, InputConstants.MOUSE_BUTTON_LEFT);
			picture(context, "embark-home");
			tab(context, 2);
			// One level more of sword skill costs more than is left. One level less gives points back.
			click(context, 145, 34, InputConstants.MOUSE_BUTTON_LEFT);
			click(context, 118, 34, InputConstants.MOUSE_BUTTON_LEFT);
			point(context, 60, 34);
			picture(context, "embark-skills");
			tab(context, 3);
			// Leaves the shield at home, and takes the dog instead of the axe and the tunic.
			click(context, 13 + 5 * 23 + 10, 37, InputConstants.MOUSE_BUTTON_RIGHT);
			click(context, 13 + 23 + 10, 37, InputConstants.MOUSE_BUTTON_RIGHT);
			click(context, 13 + 23 + 10, 60, InputConstants.MOUSE_BUTTON_RIGHT);
			click(context, 13 + 4 * 23 + 10, 129, InputConstants.MOUSE_BUTTON_LEFT);
			picture(context, "embark-goods");
			click(context, 230, 184, InputConstants.MOUSE_BUTTON_LEFT);
			context.waitFor(client -> client.gui.screen() instanceof JournalScreen, 1200);
			context.waitTicks(60);
			picture(context, "first-steps");
			List<Introduction> all = game.getServer().computeOnServer(server -> introductions(server.getPlayerList().getPlayers().getFirst()));
			context.runOnClient(client -> all.forEach(told -> {
				int tallest = told.steps().stream()
					.mapToInt(step -> client.font.split(Component.literal(step.how()), StoneScreen.PAGE - 12).size()).max().orElse(0);
				check(told.steps().size() * 15 + tallest * 9 <= Look.HEIGHT - 2 * StoneScreen.MARGIN - 18, "too long: " + told);
			}));
			click(context, 230, 80, InputConstants.MOUSE_BUTTON_LEFT);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitFor(client -> client.gui.screen() == null);
			context.waitTicks(200);
			picture(context, "embark-arrived");
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			context.waitTicks(5);
			picture(context, "embark-journal");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);

			game.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				StoryLevel.PlacedSite home = StoryModule.storyOf(player.level()).orElseThrow().place(HOME).orElseThrow();
				check(home.distance(player.getBlockX(), player.getBlockZ()) < 20, "the player is not at home");
				check(Origins.of(player).orElseThrow().civId() == HUMANS, "the player is not human");
				check(Standing.rank(player, HUMANS) == Reputation.Rank.RESPECTED, "nobody knows the player");
				check(player.getInventory().countItem(Items.STONE_SWORD) == 1, "the sword is missing");
				check(player.getInventory().countItem(Items.WRITTEN_BOOK) == 1, "the guide is missing");
				check(player.getInventory().countItem(Items.STONE_AXE) == 0 && player.getOffhandItem().isEmpty(), "the player has what they put back");
				check(!player.level().getEntitiesOfClass(Wolf.class, player.getBoundingBox().inflate(16), dog -> dog.isOwnedBy(player)).isEmpty(),
					"the dog is missing");
				player.kill(player.level());
			});
			context.waitTicks(40);
			context.runOnClient(client -> client.player.respawn());
			context.waitFor(client -> client.player != null && client.player.isAlive() && client.gui.screen() == null);
			context.waitTicks(20);
			game.getServer().runOnServer(server -> {
				ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
				StoryLevel.PlacedSite home = StoryModule.storyOf(player.level()).orElseThrow().place(HOME).orElseThrow();
				check(home.distance(player.getBlockX(), player.getBlockZ()) < 20, "death led away from home");
				check(Origins.of(player).isPresent() && !Origins.isChoosing(player), "death erased the player's past");
			});
		}
	}

	/** What someone from each town in this world would read. */
	private static List<Introduction> introductions(ServerPlayer player) {
		StoryLevel story = StoryModule.storyOf(player.level()).orElseThrow();
		return new Peoples(story.history(), story.residents()).living().stream().flatMap(people -> people.homes().stream().map(home ->
			new Narrator(story.history(), story.residents(), story.questMaker().open(List.of()), new Narrator.Traveler(home.siteId(), people.race(),
				PlayerSkills.of(player), home.x(), home.z(), Set.of(), Set.of(), false, false, civ -> civ == people.civId() ? 25 : 0,
				figure -> false)).tell())).toList();
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new IllegalStateException(message);
		}
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}

	/** Moves the pointer to a place on the slab. */
	private static void point(ClientGameTestContext context, int x, int y) {
		int left = (1920 / SCALE - Look.WIDTH) / 2, top = (1080 / SCALE - Look.HEIGHT - Look.TAB + 4) / 2 + Look.TAB - 4;
		context.getInput().setCursorPos((left + x) * SCALE, (top + y) * SCALE);
		context.waitTicks(2);
	}

	private static void click(ClientGameTestContext context, int x, int y, int button) {
		point(context, x, y);
		context.getInput().pressMouse(button);
		context.waitTicks(2);
	}

	private static void tab(ClientGameTestContext context, int index) {
		click(context, 10 + index * (Look.TAB + 2) + Look.TAB / 2, -10, InputConstants.MOUSE_BUTTON_LEFT);
	}
}
