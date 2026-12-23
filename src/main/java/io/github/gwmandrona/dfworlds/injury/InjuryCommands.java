package io.github.gwmandrona.dfworlds.injury;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.util.RandomSource;

/** {@code /df wounds}, {@code /df treat}, and {@code /df wound} to try it out. */
final class InjuryCommands {
	private static final String OFF = "Lasting wounds are off in this world. Turn them on with /gamerule dfworlds:injuries true";

	@FunctionalInterface
	private interface Action {
		String run(ServerPlayer player);
	}

	private InjuryCommands() {
	}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("df")
			.then(Commands.literal("wounds").executes(c -> run(c.getSource(), c.getSource().getPlayerOrException(), InjuryCommands::describe)))
			.then(Commands.literal("treat").executes(c -> run(c.getSource(), c.getSource().getPlayerOrException(), InjuryCommands::treat)))
			.then(Commands.literal("wound").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(c -> run(c.getSource(), c.getSource().getPlayerOrException(), InjuryCommands::wound)))));
	}

	private static int run(CommandSourceStack source, ServerPlayer player, Action action) {
		if (!source.getLevel().getGameRules().get(Injuries.INJURIES)) {
			source.sendFailure(Component.literal(OFF));
			return 0;
		}
		String answer = action.run(player);
		if (!answer.isEmpty()) {
			source.sendSuccess(() -> Component.literal(answer), false);
		}
		return 1;
	}

	private static String describe(ServerPlayer player) {
		Wounds wounds = Injuries.of(player);
		if (wounds.isEmpty()) {
			return "You have no wounds.";
		}
		StringBuilder text = new StringBuilder("Your wounds:");
		for (Wound wound : wounds.list()) {
			text.append("\n").append(wound.title()).append(wound.treated() ? " (treated)" : "").append(": ").append(wound.effect())
				.append(", ").append(wound.healsWhen());
		}
		return text.toString();
	}

	private static String treat(ServerPlayer player) {
		if (Injuries.of(player).untreated().isEmpty()) {
			return "You have nothing to treat.";
		}
		int treated = Treatment.treatAll(player, player);
		int left = Injuries.of(player).untreated().size();
		return (treated == 0 ? "" : "You treated " + treated + (treated == 1 ? " wound. " : " wounds. "))
			+ (left == 0 ? "" : "You need 1 wool, 2 string or 2 paper for each wound, and 2 sticks for a broken bone.");
	}

	private static String wound(ServerPlayer player) {
		RandomSource random = player.getRandom();
		Injuries.wound(player, Wound.fresh(Blow.NATURAL.part(random::nextDouble), Blow.NATURAL.kind(random::nextDouble)));
		return "";
	}
}
