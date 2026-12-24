package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.story.PlotGameTest;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.travel.SafeGround;
import java.util.Comparator;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.entity.EntityTypeTest;

/** Follows a villain's trail from town to town in a real client, and takes pictures. */
public class PlotClientTest implements FabricClientGameTest {
	private static final String FIGURE = "dfworlds.figure.";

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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 4000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false", "gamerule dfworlds:vampires false", "gamerule dfworlds:villains true"}) {
				game.getServer().runCommand(command);
			}
			game.getServer().runOnServer(MoodClientTest::visit);
			context.waitTicks(200);
			game.getServer().runCommand("execute as @p at @s run df plot");
			waitFor(context, game, 400, player -> PlotGameTest.crimeScene(player.level()) >= 0, "nobody committed a crime");
			context.waitTicks(10);
			picture(context, "plot-news");

			// Anyone at all can be asked first.
			arrive(context, game);
			talkTo(context, game, v -> v.entityTags().stream().anyMatch(t -> t.startsWith(FIGURE)));
			picture(context, "plot-question");
			InterfaceClientTest.reply(context, "plot:ask");
			context.waitTicks(5);
			close(context);
			int witness = game.getServer().computeOnServer(server -> PlotGameTest.figureToAsk(player(server).level(), false));
			if (witness >= 0) {
				talkTo(context, game, isFigure(witness));
				InterfaceClientTest.reply(context, "plot:ask");
				context.waitTicks(5);
				picture(context, "plot-testimony");
				close(context);
			}
			accuse(context, game, 1);
			picture(context, "plot-confession");
			InterfaceClientTest.reply(context, "plot:guards");
			context.waitTicks(5);
			close(context);
			context.waitTicks(20);

			arrive(context, game);
			accuse(context, game, 2);
			InterfaceClientTest.reply(context, "plot:spare");
			context.waitTicks(5);
			picture(context, "plot-spared");
			close(context);

			arrive(context, game);
			accuse(context, game, 3);
			picture(context, "plot-villain");
			InterfaceClientTest.reply(context, "plot:fight");
			context.waitFor(client -> client.gui.screen() == null);
			context.waitTicks(15);
			picture(context, "plot-fight");
		}
	}

	/** Hears everyone, looks at the journal, and tells whoever it fits to their face. */
	private static void accuse(ClientGameTestContext context, TestSingleplayerContext game, int step) {
		game.getServer().runOnServer(server -> PlotGameTest.askAll(player(server)));
		context.getInput().pressKey(InputConstants.KEY_J);
		context.waitForScreen(JournalScreen.class);
		context.waitTicks(5);
		InterfaceClientTest.openTab(context, JournalScreen.Tab.INQUIRY);
		context.waitTicks(3);
		picture(context, "plot-journal-" + step);
		close(context);
		int culprit = game.getServer().computeOnServer(server -> PlotGameTest.figureToAsk(player(server).level(), true));
		talkTo(context, game, isFigure(culprit));
		InterfaceClientTest.reply(context, "plot:ask");
		context.waitTicks(5);
		InterfaceClientTest.reply(context, "plot:accuse");
		context.waitTicks(5);
		InterfaceClientTest.reply(context, "plot:surely");
		context.waitTicks(5);
	}

	private static Predicate<Villager> isFigure(int id) { return v -> v.entityTags().contains(FIGURE + id); }

	/** Goes to the town that the trail leads to now, and waits until its people are up. */
	private static void arrive(ClientGameTestContext context, TestSingleplayerContext game) {
		game.getServer().runOnServer(PlotClientTest::enter);
		context.waitTicks(200);
	}

	private static void enter(MinecraftServer server) {
		ServerPlayer player = player(server);
		var place = StoryModule.storyOf(player.level()).orElseThrow().place(PlotGameTest.crimeScene(player.level())).orElseThrow();
		player.teleportTo(player.level(), place.centerX() + 0.5, place.gateY() + 1, place.centerZ() + 0.5, Set.of(), 0, 0, true);
	}

	/** Meets them in the middle of town, with nobody else in between. */
	private static void talkTo(ClientGameTestContext context, TestSingleplayerContext game, Predicate<Villager> who) {
		game.getServer().runOnServer(PlotClientTest::enter);
		waitFor(context, game, 600, player -> find(player, who) != null, "they are not at home");
		game.getServer().runOnServer(server -> {
			ServerPlayer player = player(server);
			Villager speaker = find(player, who);
			// Not every town has a flat middle.
			BlockPos at = BlockPos.betweenClosedStream(player.blockPosition().offset(-12, 0, -12), player.blockPosition().offset(12, 0, 12))
				.map(p -> SafeGround.top(player.level(), p.getX(), p.getZ())).filter(p -> IntStream.rangeClosed(-1, 3).allMatch(z -> isFree(player.level(), p.south(z))))
				.min(Comparator.comparingDouble(p -> p.distSqr(player.blockPosition()))).orElseThrow(() -> new AssertionError("no room to talk"));
			// Looks a little down, because dwarves are short.
			player.teleportTo(player.level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 0, 15, true);
			player.level().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(4)).forEach(v -> v.teleportTo(v.getX() - 8, v.getY(), v.getZ()));
			speaker.teleportTo(player.level(), at.getX() + 0.5, at.getY(), at.getZ() + 2.5, Set.of(), 180, 0, true);
			speaker.setNoAi(true);
		});
		context.waitTicks(20);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(TalkScreen.class);
		context.waitTicks(3);
	}

	private static boolean isFree(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty() && level.getBlockState(pos.above()).isAir()
			&& level.getBlockState(pos.below()).isCollisionShapeFullBlock(level, pos.below());
	}

	private static Villager find(ServerPlayer player, Predicate<Villager> who) {
		return player.level().getEntities(EntityTypeTest.forClass(Villager.class), v -> v.isAlive() && !v.isBaby() && who.test(v)).stream()
			.min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, int ticks, Function<ServerPlayer, Boolean> condition, String otherwise) {
		for (int i = 0; i < ticks; i += 10) {
			if (game.getServer().computeOnServer(server -> condition.apply(player(server)))) return;
			context.waitTicks(10);
		}
		throw new AssertionError(otherwise);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
