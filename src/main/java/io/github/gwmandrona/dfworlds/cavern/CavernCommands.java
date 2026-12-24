package io.github.gwmandrona.dfworlds.cavern;

import io.github.gwmandrona.dfworlds.terrain.DfTerrain;
import io.github.gwmandrona.dfworlds.terrain.ExportTerrain;
import java.util.Set;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;

/** {@code /df cavern}, for trying things out: it takes the player to the nearest tribe of a layer. */
final class CavernCommands {
	private static final int REACH = 1200;

	private CavernCommands() {
	}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
			dispatcher.register(Commands.literal("df").then(Commands.literal("cavern").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.then(Commands.argument("layer", IntegerArgument.integer(1, 3)).executes(context -> {
					if (visit(context.getSource().getPlayerOrException(), IntegerArgument.getInteger(context, "layer") - 1) == null) {
						context.getSource().sendFailure(Component.literal("No tribe of that layer lives near here."));
						return 0;
					}
					return 1;
				})))));
	}

	/** Puts the player at the edge of the nearest camp of a layer. Gives that tribe, or null if there is none. */
	static Tribe visit(ServerPlayer player, int layer) {
		DfTerrain terrain = ExportTerrain.of(player.level()).map(ExportTerrain::terrain).orElse(null);
		Tribe tribe = terrain == null ? null : Tribes.nearest(player.level(), terrain, layer, player.getBlockX(), player.getBlockZ(), REACH, null).orElse(null);
		if (tribe == null) {
			return null;
		}
		for (int k = 0; k < 32; k++) {
			double angle = k * Math.PI / 16;
			int x = tribe.x() + (int) Math.round(Math.cos(angle) * (Tribe.RADIUS + 2));
			int z = tribe.z() + (int) Math.round(Math.sin(angle) * (Tribe.RADIUS + 2));
			int y = terrain.cavernFloor(layer, x, z).orElse(Integer.MIN_VALUE);
			if (y > Integer.MIN_VALUE && Math.abs(y - tribe.floor()) < 5 && terrain.cavernHeight(layer, x, z) > 3 || k == 31) {
				float turn = (float) Math.toDegrees(Math.atan2(tribe.z() - z, tribe.x() - x)) - 90;
				player.teleportTo(player.level(), x + 0.5, Math.max(y, tribe.floor()) + 1, z + 0.5, Set.of(), turn, 10, true);
				break;
			}
		}
		return tribe;
	}
}
