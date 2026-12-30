package io.github.gwmandrona.dfworlds.ship;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.gwmandrona.dfworlds.building.Culture;
import io.github.gwmandrona.dfworlds.building.Kind;
import io.github.gwmandrona.dfworlds.building.Look;
import io.github.gwmandrona.dfworlds.building.Region;
import java.util.Locale;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.phys.Vec3;

/** For trying things out: /df ship cutter puts a ship into the sea before the player. */
final class ShipCommand {
	private ShipCommand() {}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
			LiteralArgumentBuilder<CommandSourceStack> kinds = Commands.literal("ship").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)));
			for (ShipKind kind : ShipKind.values()) {
				kinds.then(Commands.literal(kind.name().toLowerCase(Locale.ROOT)).executes(context -> launch(context.getSource(), kind)));
			}
			dispatcher.register(Commands.literal("df").then(kinds));
		});
	}

	private static int launch(CommandSourceStack source, ShipKind kind) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = player.level();
		Vec3 ahead = Vec3.directionFromRotation(0, player.getYRot()).scale(kind.half + 5);
		Look look = new Look(Culture.HUMAN, Region.OAK, Kind.HOME, 1, player.getRandom().nextInt(1000));
		Ship ship = Shipwright.make(level, kind, look, player.getX() + ahead.x, player.getZ() + ahead.z, player.getYRot() + 90);
		if (!ship.isFree(level)) {
			source.sendFailure(Component.literal("There is not enough water here."));
			return 0;
		}
		ship.setOwner(player.getUUID());
		ship.setTitle(ShipNames.of(ship.getUUID().getLeastSignificantBits(), false));
		level.addFreshEntity(ship);
		Fleet.of(level).note(ship);
		source.sendSuccess(() -> Component.literal(ship.title() + " lies before you."), false);
		return 1;
	}
}
