package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.creature.NamedCreatures;
import io.github.gwmandrona.dfworlds.story.LivingGameTest;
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
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Spends an evening in a tavern of the sample world in a real client, then sees the town conquered, and takes pictures. */
public class TownLifeClientTest implements FabricClientGameTest {
	/** Ashenlantern has a tavern. */
	private static final int TOWN = 5;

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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 11200",
				"gamerule advance_time false", "gamerule spawn_mobs false"}) {
				game.getServer().runCommand(command);
			}
			// In a corner, out of everybody's way.
			game.getServer().runOnServer(server -> stand(server, tavern(server).at(tavern(server).plot().width() / 2 - 1, 1, tavern(server).plot().depth() / 2 - 1), 135, 12));
			context.waitTicks(1600);
			picture(context, "town-tavern");
			int guests = game.getServer().computeOnServer(server -> {
				StoryLevel.PlacedPlot tavern = tavern(server);
				return player(server).level().getEntitiesOfClass(Villager.class, new AABB(tavern.at(0, 1, 0)).inflate(tavern.plot().width() / 2.0 - 1.5, 2, tavern.plot().depth() / 2.0 - 1.5),
					v -> NamedCreatures.figureId(v) >= 0).size();
			});
			check(guests >= 2, "Only " + guests + " townspeople in the tavern in the evening");

			game.getServer().runCommand("time set 6000");
			game.getServer().runOnServer(server -> view(server));
			context.waitTicks(100);
			picture(context, "town-in-peace");
			game.getServer().runOnServer(server -> LivingGameTest.conquer(player(server).level(), TOWN));
			context.waitTicks(100);
			picture(context, "town-conquered");
			game.getServer().runOnServer(server -> stand(server, tavern(server).at(0, 1, tavern(server).plot().depth() / 2 + 5), 180, -8));
			context.waitTicks(60);
			picture(context, "town-conquered-street");
			check(game.getServer().computeOnServer(server -> {
				StoryLevel.PlacedPlot tavern = tavern(server);
				return player(server).level().getBlockState(tavern.at(1, 3, tavern.plot().depth() / 2 + 1)).is(Blocks.WALL_BANNER.black());
			}), "no banner on the tavern");
		}
	}

	private static StoryLevel.PlacedPlot tavern(MinecraftServer server) {
		return StoryModule.storyOf(player(server).level()).orElseThrow().plotsOf(TOWN).stream()
			.filter(p -> p.plot().use() == TownPlan.Use.TAVERN).findFirst().orElseThrow();
	}

	private static void stand(MinecraftServer server, BlockPos pos, float yaw, float pitch) {
		player(server).teleportTo(player(server).level(), pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Set.of(), yaw, pitch, true);
	}

	/** The square, from above the rooftops. */
	private static void view(MinecraftServer server) {
		StoryLevel.PlacedSite town = StoryModule.storyOf(player(server).level()).orElseThrow().place(TOWN).orElseThrow();
		ServerPlayer player = player(server);
		player.getAbilities().flying = true;
		player.onUpdateAbilities();
		stand(server, new BlockPos(town.centerX(), town.gateY() + 8, town.centerZ() + 9), 180, 28);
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
