package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.property.Holding;
import io.github.gwmandrona.dfworlds.story.PropertyScenes;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads.Choice;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads.Lot;
import io.github.gwmandrona.dfworlds.ui.PropertyPayloads.Verb;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Buys land in a real client, has a house built on it, and takes pictures. */
public class PropertyClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> {
			client.getWindow().setWindowed(1920, 1080);
			client.options.renderDistance().set(10);
		});
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.SURVIVAL);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false",
				"gamerule advance_time false", "gamerule spawn_mobs false", "time set 6000", "effect give @p minecraft:resistance infinite 4 true"}) {
				game.getServer().runCommand(command);
			}
			on(game, PropertyScenes::arrive);
			UUID seller = null;
			for (int waited = 0; seller == null; waited += 10) {
				check(waited < 1200, "nobody speaks for the town");
				context.waitTicks(10);
				seller = ask(game, PropertyScenes::seller);
			}
			context.waitTicks(100);
			talk(context, game, seller);
			picture(context, "property-list");
			String plot = pick(context, lot -> !lot.own() && lot.kind() == Holding.Kind.PLOT);
			picture(context, "property-plot");
			act(context, plot, Verb.BUY);
			check(ask(game, PropertyScenes::owned) == 1, "the land was not sold");
			String own = pick(context, Lot::own);
			picture(context, "property-own");
			close(context);
			on(game, PropertyScenes::view);
			on(game, PropertyScenes::outline);
			context.waitTicks(100);
			picture(context, "property-land");
			on(game, PropertyScenes::arrive);
			context.waitTicks(40);
			talk(context, game, seller);
			act(context, own, Verb.BUILD);
			picture(context, "property-ordered");
			close(context);
			on(game, PropertyScenes::view);
			on(game, player -> PropertyScenes.hurry(player, 1200));
			context.waitTicks(60);
			picture(context, "property-building");
			on(game, player -> PropertyScenes.hurry(player, 100_000));
			context.waitTicks(60);
			picture(context, "property-built");
			on(game, PropertyScenes::enter);
			context.waitTicks(80);
			picture(context, "property-home");
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			context.waitTicks(5);
			// Below "Legend".
			LegendClientTest.click(context, 279, 181);
			context.waitTicks(10);
			picture(context, "property-journal");
			close(context);
		}
	}

	/** Asks what is for sale. */
	private static void talk(ClientGameTestContext context, TestSingleplayerContext game, UUID who) {
		for (int tries = 0; !context.computeOnClient(client -> client.gui.screen() instanceof TalkScreen); tries++) {
			check(tries < 20, "they do not talk");
			game.getServer().runOnServer(server -> MoodClientTest.face(server, who));
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(10);
		}
		if (context.computeOnClient(client -> ((TalkScreen) client.gui.screen()).replies().stream().anyMatch(r -> r.id().equals("civic.matters")))) {
			InterfaceClientTest.reply(context, "civic.matters");
			context.waitTicks(10);
		}
		InterfaceClientTest.reply(context, "civic.land");
		context.waitForScreen(PropertyScreen.class);
		context.waitTicks(5);
	}

	private static String pick(ClientGameTestContext context, Predicate<Lot> which) {
		String id = context.computeOnClient(client -> {
			PropertyScreen screen = (PropertyScreen) client.gui.screen();
			String found = screen.show().lots().stream().filter(which).findFirst().orElseThrow().id();
			screen.pick(found);
			return found;
		});
		context.waitTicks(3);
		return id;
	}

	private static void act(ClientGameTestContext context, String id, Verb verb) {
		context.runOnClient(client -> {
			PropertyScreen screen = (PropertyScreen) client.gui.screen();
			Lot lot = screen.show().lots().stream().filter(l -> l.id().equals(id)).findFirst().orElseThrow();
			Choice choice = lot.choices().stream().filter(c -> c.verb() == verb).findFirst().orElseThrow();
			check(choice.problem().isEmpty(), verb + " " + id + ": " + choice.problem() + obstacle(choice.problem()));
			screen.act(lot, verb, choice.copper());
			screen.pick(id);
		});
		context.waitTicks(10);
	}

	/** What it is that the builders do not like. */
	private static String obstacle(String problem) {
		String[] words = problem.replaceAll("[^-0-9 ]", " ").trim().split(" +");
		return words.length != 3 ? "" : " " + net.minecraft.client.Minecraft.getInstance().level.getBlockState(new net.minecraft.core.BlockPos(Integer.parseInt(words[0]), Integer.parseInt(words[1]), Integer.parseInt(words[2])));
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	private static void on(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
	}

	private static <T> T ask(TestSingleplayerContext game, Function<ServerPlayer, T> question) {
		return game.getServer().computeOnServer(server -> question.apply(server.getPlayerList().getPlayers().getFirst()));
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
