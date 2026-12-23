package io.github.gwmandrona.dfworlds.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.gwmandrona.dfworlds.curse.Affliction;
import io.github.gwmandrona.dfworlds.curse.Curses;
import io.github.gwmandrona.dfworlds.curse.WereKind;
import io.github.gwmandrona.dfworlds.story.CurseGameTest;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.entity.EntityTypeTest;

/** Finds out a vampire and lives through a full moon in a real client, and takes pictures. */
public class CurseClientTest implements FabricClientGameTest {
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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 10000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:raids false"}) {
				game.getServer().runCommand(command);
			}
			game.getServer().runOnServer(MoodClientTest::visit);
			context.waitTicks(200);
			game.getServer().runCommand("execute as @p at @s run df vampire");
			waitFor(context, game, 400, level -> CurseGameTest.vampireIn(level) != null, "no vampire came");
			hunt(context, game);
			picture(context, "vampire-death");

			game.getServer().runCommand("time set 30000");
			context.waitTicks(60);
			talkTo(context, game, CurseGameTest::witnessIn);
			picture(context, "vampire-question");
			InterfaceClientTest.reply(context, "vampire:deaths");
			context.waitTicks(5);
			picture(context, "vampire-testimony");
			close(context);
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			InterfaceClientTest.openTab(context, JournalScreen.Tab.HISTORY);
			picture(context, "vampire-journal");
			close(context);
			talkTo(context, game, CurseGameTest::vampireIn);
			InterfaceClientTest.reply(context, "vampire:deaths");
			context.waitTicks(5);
			picture(context, "vampire-lie");
			InterfaceClientTest.reply(context, "vampire:accuse");
			context.waitTicks(5);
			picture(context, "vampire-accuse");
			InterfaceClientTest.reply(context, "vampire:surely");
			// The talk ends by itself.
			context.waitFor(client -> client.gui.screen() == null);
			context.waitTicks(10);
			picture(context, "vampire-unmasked");
			game.getServer().runOnServer(server -> {
				Entity vampire = tagged(player(server).level(), Curses.VAMPIRE_TAG);
				vampire.hurtServer(player(server).level(), player(server).level().damageSources().playerAttack(player(server)), 10_000);
				player(server).getInventory().setItem(0, Affliction.blood());
			});
			context.waitTicks(30);
			picture(context, "vampire-slain");

			game.getServer().runOnServer(server -> {
				Entity someone = player(server).level().getEntities(EntityTypeTest.forClass(Villager.class),
					v -> v.isAlive() && !v.isBaby() && v.hasCustomName()).stream().min((a, b) -> Double.compare(a.distanceToSqr(player(server)), b.distanceToSqr(player(server)))).orElseThrow();
				CurseGameTest.biteSomeone(player(server).level(), someone);
			});
			game.getServer().runCommand("gamerule advance_time true");
			game.getServer().runCommand("execute as @p at @s run df moon");
			waitFor(context, game, 800, level -> tagged(level, Curses.WERE_TAG) != null, "nobody turned");
			game.getServer().runCommand("effect give @p night_vision 60 0 true");
			bring(context, game, level -> tagged(level, Curses.WERE_TAG));
			picture(context, "werewolf");
			game.getServer().runOnServer(server -> Affliction.bite(player(server), WereKind.WEREWOLF));
			context.waitTicks(20);
			context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(5);
			picture(context, "werewolf-you");
			context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
			context.getInput().pressKey(InputConstants.KEY_J);
			context.waitForScreen(JournalScreen.class);
			context.waitTicks(5);
			picture(context, "werewolf-journal");
			close(context);
			game.getServer().runCommand("time add 10500");
			waitFor(context, game, 100, level -> tagged(level, Curses.WERE_TAG) == null && !Affliction.isChanged(level.players().getFirst()), "nobody turned back");
		}
	}

	/** Lets the night go by from a rooftop's distance, and says how the vampire fared among real houses. */
	private static void hunt(ClientGameTestContext context, TestSingleplayerContext game) {
		game.getServer().runCommand("time set 14000");
		// Nobody is watching the streets from up there.
		game.getServer().runOnServer(server -> player(server).teleportTo(player(server).level(), player(server).getX(), player(server).getY() + 60, player(server).getZ(), Set.of(), 0, -90, true));
		game.getServer().runOnServer(server -> player(server).getAbilities().flying = true);
		game.getServer().runOnServer(server -> player(server).onUpdateAbilities());
		int waited = 0;
		while (waited < 2400 && !game.getServer().computeOnServer(server -> CurseGameTest.hasKilled(player(server).level()))) {
			context.waitTicks(20);
			waited += 20;
		}
		boolean reached = waited < 2400;
		System.out.println("The vampire " + (reached ? "reached the victim after " + waited + " ticks" : "never reached the victim"));
		if (!reached) {
			game.getServer().runCommand("time set 21500");
			waitFor(context, game, 100, CurseGameTest::hasKilled, "nobody died");
		}
		game.getServer().runOnServer(MoodClientTest::visit);
		context.waitTicks(40);
	}

	/** Meets them in the middle of town, because at home someone else may stand in between. */
	private static void talkTo(ClientGameTestContext context, TestSingleplayerContext game, Function<ServerLevel, Entity> who) {
		bring(context, game, who);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitForScreen(TalkScreen.class);
		context.waitTicks(3);
	}

	private static void bring(ClientGameTestContext context, TestSingleplayerContext game, Function<ServerLevel, Entity> who) {
		game.getServer().runOnServer(MoodClientTest::visit);
		context.waitTicks(20);
		game.getServer().runOnServer(server -> {
			ServerPlayer player = player(server);
			Entity speaker = who.apply(player.level());
			// Nobody else in between, such as whoever spoke last.
			player.level().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(4)).forEach(v -> v.teleportTo(v.getX() - 8, v.getY(), v.getZ()));
			speaker.teleportTo(player.level(), player.getX(), player.getY(), player.getZ() + 2.5, Set.of(), 180, 0, true);
			((Mob) speaker).setNoAi(true);
		});
		context.waitTicks(20);
	}

	private static void close(ClientGameTestContext context) {
		context.getInput().pressKey(InputConstants.KEY_ESCAPE);
		context.waitFor(client -> client.gui.screen() == null);
	}

	private interface Condition { boolean holds(ServerLevel level); }

	private static void waitFor(ClientGameTestContext context, TestSingleplayerContext game, int ticks, Condition condition, String otherwise) {
		for (int i = 0; i < ticks; i += 10) {
			if (game.getServer().computeOnServer(server -> condition.holds(player(server).level()))) return;
			context.waitTicks(10);
		}
		throw new AssertionError(otherwise);
	}

	private static Entity tagged(ServerLevel level, String tag) {
		return level.getEntities(EntityTypeTest.forClass(Mob.class), m -> m.isAlive() && m.entityTags().contains(tag)).stream().findFirst().orElse(null);
	}

	private static ServerPlayer player(MinecraftServer server) { return server.getPlayerList().getPlayers().getFirst(); }

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
