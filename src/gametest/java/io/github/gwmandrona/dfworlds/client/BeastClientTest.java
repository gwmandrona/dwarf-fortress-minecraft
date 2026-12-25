package io.github.gwmandrona.dfworlds.client;

import io.github.gwmandrona.dfworlds.beast.Attack;
import io.github.gwmandrona.dfworlds.beast.Form;
import io.github.gwmandrona.dfworlds.beast.Shape;
import io.github.gwmandrona.dfworlds.beast.Stuff;
import io.github.gwmandrona.dfworlds.creature.BeastScenes;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** Draws forgotten beasts of every kind in a real client, and takes pictures. */
public class BeastClientTest implements FabricClientGameTest {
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
			for (String command : new String[] {"gamerule send_command_feedback false", "gamerule show_advancement_messages false", "time set 6000",
				"gamerule advance_time false", "gamerule spawn_mobs false", "gamerule dfworlds:cavern_creatures false"}) {
				game.getServer().runCommand(command);
			}
			context.runOnClient(client -> client.gui.hud.toggle());
			List<Form> shapes = new ArrayList<>();
			for (Shape shape : Shape.values()) shapes.addAll(BeastScenes.some(1, form -> form.shape() == shape && form.stuff() == Stuff.FLESH));
			onServer(game, player -> BeastScenes.show(player, shapes.subList(0, 8), 2));
			context.waitTicks(60);
			picture(context, "beasts-shapes-1");
			onServer(game, player -> BeastScenes.show(player, shapes.subList(8, 15), 2));
			context.waitTicks(60);
			picture(context, "beasts-shapes-2");
			List<Form> stuffs = new ArrayList<>();
			for (Stuff stuff : Stuff.values()) if (stuff != Stuff.FLESH) stuffs.addAll(BeastScenes.some(1, form -> form.stuff() == stuff && form.shape().ordinal() == stuff.ordinal() % 15));
			onServer(game, player -> BeastScenes.show(player, stuffs, 3));
			context.waitTicks(60);
			picture(context, "beasts-materials");
			for (Attack attack : List.of(Attack.FIRE, Attack.GAS, Attack.DUST, Attack.SPITTLE, Attack.WEBS)) {
				onServer(game, player -> BeastScenes.fight(player, attack));
				context.waitTicks(48);
				picture(context, "beasts-" + attack.name().toLowerCase(Locale.ROOT));
			}
		}
	}

	private static void onServer(TestSingleplayerContext game, Consumer<ServerPlayer> action) {
		game.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
	}

	private static void picture(ClientGameTestContext context, String name) {
		context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
	}
}
