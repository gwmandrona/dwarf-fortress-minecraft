package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.doom.Origin;
import io.github.gwmandrona.dfworlds.story.ThreatGameTest;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Looks at the great threat in a real client: a foothold, its seat, the fight and the journal. DFWORLDS_THREAT picks where it comes from, such as "king,god". */
public class ThreatClientTest implements FabricClientGameTest {
	private static final String WANTED = System.getenv().getOrDefault("DFWORLDS_THREAT", "beast");

	@Override
	public void runTest(ClientGameTestContext context) {
		small(context, true);
		try (TestSingleplayerContext game = context.worldBuilder().setUseConsistentSettings(false).adjustSettings(settings -> {
			settings.setWorldType(settings.getNormalPresetList().stream()
				.filter(type -> type.preset().is(Identifier.parse("dfworlds:dwarf_fortress"))).findFirst().orElseThrow());
			settings.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			settings.setAllowCommands(true);
		}).create()) {
			EmbarkClientTest.skip(context);
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 6000", "gamerule advance_time false", "gamerule advance_weather false",
				"gamerule spawn_mobs false", "gamerule dfworlds:raids false", "gamerule dfworlds:great_threat true", "effect give @a minecraft:night_vision infinite 0 true"}) game.getServer().runCommand(command);
			for (String name : WANTED.split(",")) {
				Origin origin = Origin.valueOf(name.toUpperCase(java.util.Locale.ROOT));
				onServer(game, player -> {
					ThreatGameTest.end(player.level());
					ThreatGameTest.begin(player.level(), origin, 4);
				});
				boolean there = game.getServer().computeOnServer(server -> ThreatGameTest.learn(server.getPlayerList().getPlayers().getFirst()) == origin);
				if (!there) throw new IllegalStateException("This world has nobody for " + origin);
				look(context, game, false, name + "-foothold", 24, 12, 25);
				game.getServer().runCommand("time set 13000");
				look(context, game, true, name + "-seat", 46, 20, 20);
				game.getServer().runCommand("gamemode survival @a");
				game.getServer().runCommand("effect give @a minecraft:resistance infinite 4 true");
				onServer(game, player -> {
					BlockPos middle = ThreatGameTest.middle(player.level(), true);
					player.teleportTo(middle.getX() + 0.5, middle.getY() + 1, middle.getZ() + 13.5);
				});
				for (int i = 0; i < 20 && !game.getServer().computeOnServer(server -> ThreatGameTest.foe(server.overworld()) != null); i++) context.waitTicks(10);
				context.waitTicks(30);
				face(game);
				picture(context, name + "-fight");
				game.getServer().runCommand("gamemode creative @a");
				game.getServer().runCommand("time set 6000");
			}
			context.getInput().pressKey(DfWorldsClient.journalKey());
			context.waitForScreen(JournalScreen.class);
			context.runOnClient(client -> ((JournalScreen) client.gui.screen()).open(JournalScreen.Tab.THREAT));
			context.waitTicks(20);
			picture(context, "journal");
		}
	}

	private static void face(TestSingleplayerContext game) {
		onServer(game, player -> player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, ThreatGameTest.foe(player.level()).getEyePosition()));
	}

	/** From the south, this far away and this high above the floor. */
	private static void look(ClientGameTestContext context, TestSingleplayerContext game, boolean seat, String name, int away, int high, int down) {
		onServer(game, player -> {
			if (!ThreatGameTest.visit(player, seat)) throw new IllegalStateException("No way to it");
			player.getAbilities().flying = true;
			player.onUpdateAbilities();
			BlockPos middle = ThreatGameTest.middle(player.level(), seat);
			player.teleportTo(player.level(), middle.getX() + 0.5 + away / 3.0, middle.getY() + high, middle.getZ() + away, java.util.Set.of(), 162, down, false);
		});
		context.waitTicks(160);
		context.runOnClient(client -> client.gui.hud.toggle());
		picture(context, name);
		context.runOnClient(client -> client.gui.hud.toggle());
	}

	private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) { game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst())); }

	/** Waiting is several times faster in a small window. */
	private static void small(ClientGameTestContext context, boolean small) { context.runOnClient(client -> client.getWindow().setWindowed(small ? 320 : 1920, small ? 180 : 1080)); }

	private static void picture(ClientGameTestContext context, String name) {
		small(context, false);
		context.waitTicks(6);
		context.takeScreenshot(TestScreenshotOptions.of("threat-" + name).disableCounterPrefix());
		small(context, true);
	}
}
