package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.story.MoodGameTest;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.entity.EntityTypeTest;

/** Helps someone through a strange mood in a real client, and takes pictures. */
public class MoodClientTest implements FabricClientGameTest {
	/** A town above ground in the sample world. */
	private static final int TOWN = 6;

	/** Something of every kind that can be asked for, enough for anything. */
	private static final String[] MATERIALS = {"iron_ingot", "stone", "oak_log", "amethyst_shard", "bone", "leather", "white_wool", "glass", "rotten_flesh"};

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
			game.getServer().runOnServer(MoodClientTest::visit);
			context.waitTicks(200);
			game.getServer().runCommand("execute as @p at @s run df mood");
			context.waitTicks(40);
			UUID maker = game.getServer().computeOnServer(server -> player(server).level().getEntities(EntityTypeTest.forClass(Villager.class),
				v -> v.entityTags().contains(Listening.ABSORBED_TAG)).stream().findFirst().orElseThrow(() -> new AssertionError("nobody is in a mood")).getUUID());
			game.getServer().runOnServer(server -> face(server, maker));
			context.waitTicks(40);
			picture(context, "mood-struck");
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(3);
			picture(context, "mood-demands");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitTicks(3);
			for (String item : MATERIALS) game.getServer().runCommand("give @p minecraft:" + item + " 64");
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(3);
			picture(context, "mood-offers");
			// The first reply always hands over something that is still missing.
			for (int i = 0; i < 4 && !game.getServer().computeOnServer(server -> MoodGameTest.hasEverything(player(server).level())); i++) {
				context.getInput().pressKey(InputConstants.KEY_1);
				context.waitTicks(10);
			}
			picture(context, "mood-working");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			game.getServer().runOnServer(server -> MoodGameTest.hurry(player(server).level()));
			context.waitTicks(100);
			// They go on with their day once it is done.
			game.getServer().runOnServer(server -> face(server, maker));
			context.waitTicks(5);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitForScreen(TalkScreen.class);
			context.waitTicks(3);
			picture(context, "mood-gift");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			for (String item : MATERIALS) game.getServer().runCommand("clear @p minecraft:" + item);
			context.waitTicks(5);
			check(game.getServer().computeOnServer(server -> player(server).getInventory().getNonEquipmentItems().stream().filter(s -> !s.isEmpty()).count()) == 1,
				"the player has not got exactly one thing");
			game.getServer().runOnServer(server -> {
				var inventory = player(server).getInventory();
				int slot = 0;
				while (inventory.getItem(slot).isEmpty()) slot++;
				inventory.setItem(0, inventory.removeItemNoUpdate(slot));
			});
			game.getServer().runCommand("gamemode survival @p");
			context.waitTicks(5);
			picture(context, "mood-artifact");
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitForScreen(InventoryScreen.class);
			// Over the first slot of the hotbar.
			double[] at = context.computeOnClient(client -> new double[] {(client.gui.screen().width - 176) / 2 + 16, (client.gui.screen().height - 166) / 2 + 150,
				client.getWindow().getGuiScale()});
			context.getInput().setCursorPos(at[0] * at[2], at[1] * at[2]);
			context.waitTicks(5);
			picture(context, "mood-artifact-inventory");
			context.getInput().pressKey(InputConstants.KEY_ESCAPE);
			context.waitFor(client -> client.gui.screen() == null);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			InterfaceClientTest.openTab(context, JournalScreen.Tab.RELATIONSHIPS);
			picture(context, "mood-friend");
		}
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void check(boolean condition, String message) {
		if (!condition) throw new AssertionError(message);
	}

	static void visit(MinecraftServer server) {
		ServerPlayer player = player(server);
		var place = StoryModule.storyOf(player.level()).orElseThrow().place(TOWN).orElseThrow();
		player.teleportTo(player.level(), place.centerX() + 0.5, place.gateY() + 1, place.centerZ() + 0.5, Set.of(), 0, 0, true);
	}

	/** Two steps in front of this person, or one where there is no room, with no door or wall between. */
	static void face(MinecraftServer server, UUID who) {
		ServerPlayer player = player(server);
		Entity maker = player.level().getEntity(who);
		BlockPos at = maker.blockPosition();
		// Tall grass around them would catch the click.
		for (BlockPos pos : new BlockPos[] {at.above(), at}) {
			if (player.level().getBlockState(pos).canBeReplaced()) player.level().removeBlock(pos, false);
		}
		for (int steps = 2; steps > 0; steps--) {
			for (Direction way : new Direction[] {Direction.SOUTH, Direction.NORTH, Direction.EAST, Direction.WEST}) {
				if (!IntStream.rangeClosed(1, steps).mapToObj(step -> at.relative(way, step)).allMatch(p -> isFree(player.level(), p))) continue;
				BlockPos side = at.relative(way, steps);
				double dx = maker.getX() - side.getX() - 0.5, dz = maker.getZ() - side.getZ() - 0.5;
				player.teleportTo(player.level(), side.getX() + 0.5, side.getY(), side.getZ() + 0.5, Set.of(), (float) Math.toDegrees(Math.atan2(-dx, dz)), 5, true);
				return;
			}
		}
		throw new AssertionError("no room in front of them");
	}

	private static boolean isFree(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir();
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
