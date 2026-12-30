package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.blight.Blight;
import io.github.gwmandrona.dfworlds.blight.CursedLands;
import io.github.gwmandrona.dfworlds.blight.CursedScenes;
import io.github.gwmandrona.dfworlds.creature.Behemoth;
import io.github.gwmandrona.dfworlds.creature.Turned;
import io.github.gwmandrona.dfworlds.story.WildsScenes;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/** Sees cursed rain, clouds from afar and from inside, husks and the dead that get up, and takes pictures. */
public class CursedClientTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		context.runOnClient(client -> client.options.renderDistance().set(8));
		size(context, true);
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 5000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false", "gamerule dfworlds:cursed_lands true"}) {
				game.getServer().runCommand(command);
			}
			BlockPos husks = land(game, CursedScenes::hasHusks);
			game.getServer().runOnServer(server -> WildsScenes.look(player(server), husks, 26, 30, 8));
			pause(context, 200);
			picture(context, "cursed-first-visit");
			for (String animal : new String[] {"cow", "sheep", "pig"}) {
				game.getServer().runCommand("summon %s %d %d %d".formatted(animal, husks.getX() + animal.length() * 2 - 8, husks.getY() + 1, husks.getZ() + 2));
			}
			game.getServer().runOnServer(server -> CursedScenes.cloud(player(server).level(), husks));
			pause(context, 160);
			picture(context, "cursed-cloud-afar");
			check(context, client -> CursedSky.rain() == 0, "It rains out of nowhere");
			game.getServer().runOnServer(server -> WildsScenes.look(player(server), husks, 6, 5, 2));
			pause(context, 100);
			picture(context, "cursed-cloud-inside");
			game.getServer().runOnServer(server -> CursedScenes.clear(player(server)));
			pause(context, 160);
			game.getServer().runOnServer(server -> WildsScenes.look(player(server), husks, 6, 5, 1));
			face(game, mob -> mob instanceof Behemoth);
			context.waitTicks(5);
			picture(context, "cursed-husks");

			BlockPos rain = land(game, blight -> blight.rain() != null && blight.rain().name().endsWith("blood"));
			game.getServer().runOnServer(server -> {
				WildsScenes.look(player(server), rain, 14, 16, 4);
				player(server).setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
			});
			pause(context, 260);
			game.getServer().runOnServer(server -> {
				player(server).setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				player(server).getAbilities().mayfly = true;
				WildsScenes.look(player(server), rain, 14, 16, 4);
				CursedLands.call(player(server), Blight.Kind.RAIN, 100);
			});
			pause(context, 60);
			picture(context, "cursed-rain-warning");
			pause(context, 300);
			picture(context, "cursed-rain");
			check(context, client -> CursedSky.rain() == 1, "It does not rain");
			game.getServer().runCommand("execute in minecraft:the_nether run teleport @p 0 120 0");
			pause(context, 120);
			check(context, client -> CursedSky.rain() == 0, "The rain comes along to the Nether");
			game.getServer().runCommand("execute in minecraft:overworld run teleport @p %d %d %d".formatted(rain.getX(), rain.getY() + 6, rain.getZ()));
			pause(context, 160);
			check(context, client -> CursedSky.rain() == 1, "It does not rain any more after a visit to the Nether");
			game.getServer().runOnServer(server -> CursedScenes.clear(player(server)));
			pause(context, 80);
			check(context, client -> CursedSky.rain() == 0, "The rain does not stop");

			BlockPos graves = land(game, Blight::restless);
			game.getServer().runCommand("effect give @a minecraft:resistance infinite 4 true");
			game.getServer().runCommand("item replace entity @a armor.head with dfworlds:waxed_hood");
			game.getServer().runCommand("item replace entity @a weapon.mainhand with dfworlds:gutter_cruor");
			game.getServer().runCommand("item replace entity @a hotbar.1 with dfworlds:sliver_barb 3");
			game.getServer().runCommand("item replace entity @a hotbar.2 with dfworlds:waxed_hood");
			game.getServer().runOnServer(server -> {
				WildsScenes.look(player(server), graves, 2, 2, 0);
				player(server).getAbilities().flying = false;
				player(server).onUpdateAbilities();
			});
			pause(context, 160);
			game.getServer().runOnServer(server -> {
				CursedScenes.sprout(player(server));
				CursedLands.call(player(server), Blight.Kind.RISING, 20);
			});
			pause(context, 420);
			face(game, mob -> mob.entityTags().contains(Turned.RISEN_TAG));
			context.waitTicks(4);
			picture(context, "cursed-dead");
			game.getServer().runOnServer(server -> CursedScenes.clear(player(server)));
			waitForPeace(context, game);
			for (int side : new int[] {-2, 2, 3}) game.getServer().runCommand("execute as @p at @s rotated ~ 0 run setblock ^%d ^ ^ dfworlds:sliver_barb".formatted(side));
			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(4);
			picture(context, "cursed-hood");
			context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
		}
	}

	private static BlockPos land(TestSingleplayerContext game, Predicate<Blight> kind) { return game.getServer().computeOnServer(server -> CursedScenes.land(player(server).level(), kind)); }

	private static void waitForPeace(ClientGameTestContext context, TestSingleplayerContext game) {
		pause(context, 220);
		if (game.getServer().computeOnServer(server -> player(server).level().getEntitiesOfClass(Mob.class, player(server).getBoundingBox().inflate(40), mob -> mob.entityTags().contains(Turned.RISEN_TAG)).size()) > 0) {
			throw new IllegalStateException("The dead stay up");
		}
	}

	/** Turns to one of these. */
	private static void face(TestSingleplayerContext game, Predicate<Mob> who) {
		game.getServer().runOnServer(server -> {
			ServerPlayer player = player(server);
			var dead = player.level().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(40), who);
			if (dead.isEmpty()) throw new IllegalStateException("Nobody is there");
			player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, dead.getFirst().getEyePosition());
		});
	}

	private static void check(ClientGameTestContext context, Predicate<net.minecraft.client.Minecraft> condition, String problem) {
		if (!context.computeOnClient(condition::test)) throw new IllegalStateException(problem);
	}

	/** While nothing is to be seen, a small window saves most of the drawing, which takes longest where there is no graphics card. */
	private static void size(ClientGameTestContext context, boolean large) {
		context.runOnClient(client -> client.getWindow().setWindowed(large ? 1920 : 320, large ? 1080 : 180));
		context.waitTicks(3);
	}

	private static void pause(ClientGameTestContext context, int ticks) {
		size(context, false);
		context.waitTicks(ticks);
		size(context, true);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
