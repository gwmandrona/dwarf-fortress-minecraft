package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.creature.MobRoles;
import io.github.gwmandrona.dfworlds.creature.Necromancers;
import io.github.gwmandrona.dfworlds.story.BookScenes;
import java.util.Set;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.LecternScreen;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Reads books in a library, a hall and a tower of the sample world in a real client, says the words of a slab, and takes pictures. */
public class BookClientTest implements FabricClientGameTest {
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
				"gamerule advance_time false", "gamerule spawn_mobs false"}) {
				game.getServer().runCommand(command);
			}
			server(game, player -> BookScenes.enterLibrary(player, false));
			context.waitTicks(120);
			picture(context, "book-library");
			server(game, player -> BookScenes.enterLibrary(player, true));
			context.waitTicks(20);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(LecternScreen.class);
			context.waitTicks(5);
			picture(context, "book-shelf-first");
			context.getInput().pressKey(InputConstants.KEY_PAGEDOWN);
			context.waitTicks(5);
			picture(context, "book-shelf-second");
			close(context);
			server(game, BookScenes::trade);
			context.waitTicks(15);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(MerchantScreen.class);
			context.waitTicks(5);
			picture(context, "book-keeper");
			close(context);
			server(game, player -> BookScenes.enterHall(player, false));
			context.waitTicks(20);
			picture(context, "book-hall");
			server(game, player -> BookScenes.enterHall(player, true));
			context.waitTicks(120);
			picture(context, "book-tower");
			server(game, BookScenes::clearTheWay);
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(LecternScreen.class);
			context.waitTicks(5);
			context.getInput().pressKey(InputConstants.KEY_PAGEDOWN);
			context.waitTicks(5);
			picture(context, "book-notes");
			close(context);

			server(game, player -> BookScenes.enterSquare(player, false));
			server(game, BookScenes::giveSlab);
			context.waitTicks(100);
			picture(context, "book-slab");
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(BookViewScreen.class);
			for (int page = 0; page < 12; page++) {
				context.getInput().pressKey(InputConstants.KEY_PAGEDOWN);
				context.waitTicks(1);
				if (page == 0) picture(context, "book-slab-words");
			}
			picture(context, "book-slab-last");
			// The words are in the fifth or sixth line of the page.
			for (int y = 80; y < 140 && context.computeOnClient(client -> client.gui.screen() instanceof BookViewScreen); y += 6) {
				context.getInput().setCursorPos((1920 / 4 / 2 - 30) * 4, y * 4);
				context.waitTicks(1);
				context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
				context.waitTicks(3);
			}
			context.waitTicks(10);
			picture(context, "book-learned");
			check(game.getServer().computeOnServer(server -> Necromancers.isNecromancer(server.getPlayerList().getPlayers().getFirst())), "the words did nothing");
			game.getServer().runCommand("gamemode survival @p");
			// Guards would strike them down in the town.
			server(game, player -> BookScenes.enterSquare(player, true));
			context.waitTicks(100);
			// A clearing, because the jungle hides everything.
			game.getServer().runCommand("execute at @p run fill ~-14 ~ ~-14 ~14 ~12 ~14 minecraft:air");
			game.getServer().runCommand("execute at @p run fill ~-14 ~-1 ~-14 ~14 ~-1 ~14 minecraft:grass_block");
			context.waitTicks(20);
			server(game, player -> {
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BONE, 32));
				for (int i = 0; i < 3; i++) {
					Mob fallen = EntityTypes.VILLAGER.create(player.level(), null, player.blockPosition().offset(i * 2 - 2, 0, -3), EntitySpawnReason.EVENT, false, false);
					player.level().addFreshEntity(fallen);
					MobRoles.serve(fallen, 1);
					if (i < 2) fallen.kill(player.level());
				}
			});
			context.waitTicks(30);
			for (int i = 0; i < 3; i++) {
				context.getInput().pressKey(options -> options.keyUse);
				context.waitTicks(105);
			}
			server(game, player -> player.teleportTo(player.level(), player.getX(), player.getY(), player.getZ() + 5, Set.of(), 180, 8, true));
			context.waitTicks(5);
			picture(context, "book-risen");
			check(game.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().level().getEntitiesOfClass(Mob.class,
				server.getPlayerList().getPlayers().getFirst().getBoundingBox().inflate(24), m -> Necromancers.isServantOf(m, server.getPlayerList().getPlayers().getFirst())).size()) >= 2, "nobody rose");
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			context.waitTicks(20);
			picture(context, "book-journal");
		}
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	private static void server(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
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
