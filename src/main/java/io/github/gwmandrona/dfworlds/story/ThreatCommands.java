package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.doom.Doom;
import io.github.gwmandrona.dfworlds.doom.DoomData;
import io.github.gwmandrona.dfworlds.doom.DoomModule;
import io.github.gwmandrona.dfworlds.doom.Origin;
import io.github.gwmandrona.dfworlds.doom.Truth;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import java.util.Comparator;
import java.util.Locale;
import java.util.Set;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.ItemStack;

/** /df doom: tells what is on the journal's page, and with cheats brings on the great threat to try it out. */
final class ThreatCommands {
	private ThreatCommands() {}

	private interface Action { boolean run(Threat threat, ServerPlayer player); }

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
			var gamemaster = Commands.<CommandSourceStack>hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER));
			var doom = Commands.literal("doom").executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				var view = ThreatPage.view(player);
				view.rows().forEach(row -> player.sendSystemMessage(Component.literal(row.text())));
				view.towns().forEach(row -> player.sendSystemMessage(Component.literal(row.text())));
				return 1;
			});
			var begin = Commands.literal("begin").requires(gamemaster).executes(c -> run(c.getSource(), (t, p) -> begin(t, null)));
			for (Origin origin : Origin.values()) begin.then(Commands.literal(origin.name().toLowerCase(Locale.ROOT)).executes(c -> run(c.getSource(), (t, p) -> begin(t, origin))));
			doom.then(begin);
			doom.then(Commands.literal("stage").requires(gamemaster).then(Commands.argument("stage", IntegerArgument.integer(1, Doom.LAST_STAGE)).executes(c -> {
				int stage = IntegerArgument.getInteger(c, "stage");
				return run(c.getSource(), (t, p) -> !t.living().hasten(null, stage, null).isEmpty());
			})));
			doom.then(Commands.literal("truths").requires(gamemaster).executes(c -> run(c.getSource(), (t, p) -> {
				if (t.doom() == null) return false;
				for (Truth truth : Truth.values()) t.learn(p, truth);
				return true;
			})));
			doom.then(Commands.literal("gear").requires(gamemaster).executes(c -> run(c.getSource(), (t, p) -> {
				if (t.doom() == null) return false;
				Purse.give(p, new ItemStack(DoomModule.SHARD, 6));
				Purse.give(p, DoomModule.token(t.doom()));
				Purse.give(p, new ItemStack(DoomModule.PAGE, 4));
				return true;
			})));
			doom.then(Commands.literal("herald").requires(gamemaster).executes(c -> run(c.getSource(), (t, p) -> t.story().placeAt(p.getBlockX(), p.getBlockZ()).filter(town -> t.send(p, town)).isPresent())));
			doom.then(Commands.literal("foothold").requires(gamemaster).executes(c -> run(c.getSource(), (t, p) -> go(t, p, foothold(t, p)))));
			doom.then(Commands.literal("seat").requires(gamemaster).executes(c -> run(c.getSource(), (t, p) -> {
				if (t.doom() == null || t.doom().stage() < 2) t.living().hasten(null, 2, null);
				return go(t, p, DoomData.SEAT);
			})));
			dispatcher.register(Commands.literal("df").then(doom));
		});
	}

	private static int run(CommandSourceStack source, Action action) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		Threat threat = Threat.at(player).filter(t -> t.living().canGoOn()).orElse(null);
		if (threat != null && action.run(threat, player)) return 1;
		source.sendFailure(Component.literal("That is not possible here."));
		return 0;
	}

	static boolean begin(Threat threat, Origin origin) { return threat.doom() == null && !threat.living().hasten(origin, 1, null).isEmpty(); }

	/** The nearest foothold, or a new one not far from the player. */
	private static int foothold(Threat threat, ServerPlayer player) {
		if (threat.doom() == null || threat.doom().standing().isEmpty()) threat.living().hasten(null, 2, WorldScale.of(threat.story().world()).tileAt(player.getBlockX() + 200, player.getBlockZ()));
		return threat.doom() == null ? -2 : threat.doom().standing().stream().min(Comparator.comparingInt(h -> h.at().distance(player.getBlockX(), player.getBlockZ()))).map(Doom.Hold::id).orElse(-2);
	}

	/** Takes a player to the edge of a place, and has it stand at once. */
	static boolean go(Threat threat, ServerPlayer player, int hold) {
		if (threat.doom() == null || hold < DoomData.SEAT) return false;
		ServerLevel level = threat.level();
		Doom.Spot at = threat.spot(hold);
		int reach = ThreatPlaces.radiusOf(hold) + 12;
		for (int x = at.x() - reach - 96 >> 4; x <= at.x() + reach + 96 >> 4; x++) for (int z = at.z() - reach - 96 >> 4; z <= at.z() + reach + 96 >> 4; z++) if (Math.hypot((x << 4) + 8 - at.x(), (z << 4) + 8 - at.z()) < reach + 24) level.getChunk(x, z);
		BlockPos middle = threat.raise(hold);
		BlockPos edge = ThreatPlaces.floorAt(threat.story(), middle.getX(), middle.getZ() + reach + 8);
		player.teleportTo(level, edge.getX() + 0.5, Math.max(edge.getY(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, edge.getX(), edge.getZ())), edge.getZ() + 0.5, Set.of(), 180, 0, true);
		Threat.say(player, threat.data().isBuilt(hold) ? "It is to the north of you." : "There was no room for it to stand.", ChatFormatting.GRAY);
		return true;
	}
}
