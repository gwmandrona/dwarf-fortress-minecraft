package io.github.gwmandrona.dfworlds.guild;

import net.minecraft.commands.arguments.IntegerArgument;
import io.github.gwmandrona.dfworlds.civic.Purse;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.ItemStack;

/** /df guild: tells about the nearest guilds, and with cheats gives everything to try out. */
final class GuildCommands {
	private GuildCommands() {}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
			var gamemaster = Commands.<CommandSourceStack>hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER));
			var guild = Commands.literal("guild").executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				var view = GuildPage.view(player);
				view.rows().forEach(row -> player.sendSystemMessage(Component.literal(row.text())));
				view.towns().forEach(row -> player.sendSystemMessage(Component.literal(row.text())));
				return 1;
			});
			for (Craft craft : Craft.values()) {
				var join = Commands.literal(craft.title()).requires(gamemaster);
				for (GuildRank rank : GuildRank.values()) {
					join.then(Commands.literal(rank.title()).executes(c -> join(c.getSource().getPlayerOrException(), craft, rank) ? 1 : 0));
				}
				guild.then(join);
			}
			guild.then(Commands.literal("secrets").requires(gamemaster).executes(c -> {
				GuildData.change(c.getSource().getPlayerOrException(), m -> {
					m.learnAll();
					return null;
				});
				return 1;
			}));
			guild.then(Commands.literal("tools").requires(gamemaster).executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				Purse.give(player, new ItemStack(GuildModule.TOOLS));
				Random dice = new Random();
				for (int i = 0; i < 4; i++) Purse.give(player, ValuableItem.stack(Valuable.of(dice, 2), -1, "a far place"));
				return 1;
			}));
			guild.then(Commands.literal("honor").requires(gamemaster).then(Commands.argument("amount", IntegerArgument.integer(0, 1000)).executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				int amount = IntegerArgument.getInteger(c, "amount");
				return GuildData.change(player, m -> {
					List<GuildData.Place> places = m.places();
					places.forEach(p -> m.put(new GuildData.Place(p.guild(), p.rank(), p.honor() + amount)));
					return places.size();
				});
			})));
			guild.then(Commands.literal("council").requires(gamemaster).executes(c -> {
				ServerPlayer player = c.getSource().getPlayerOrException();
				GuildData.of(player).places().forEach(p -> StoryModule.order(player, GuildOrder.of(GuildOrder.Kind.COUNCIL, p.guild())).forEach(line -> GuildModule.tell(player, line)));
				return 1;
			}));
			dispatcher.register(Commands.literal("df").then(guild));
		});
	}

	/** Makes somebody a member of the nearest guild of a craft, with everything that comes with a rank. */
	static boolean join(ServerPlayer player, Craft craft, GuildRank rank) {
		int here = StoryModule.storyOf(player.level()).flatMap(s -> s.places().stream().min(Comparator.comparingInt(p -> p.distance(player.getBlockX(), player.getBlockZ())))).map(p -> p.site().id()).orElse(-1);
		Chapter chapter = StoryModule.guilds(player.level()).stream().filter(c -> c.guild().craft() == craft && c.stands())
			.min(Comparator.comparingInt(c -> c.houses().stream().mapToInt(h -> GuildModule.distance(player.level(), here, h)).min().orElse(0))).orElse(null);
		if (chapter == null) return false;
		Guild guild = chapter.guild();
		GuildData.change(player, m -> {
			m.places().stream().filter(p -> GuildModule.chapter(player.level(), p.guild()) instanceof Chapter c && c.guild().craft() == craft).forEach(p -> m.leave(p.guild()));
			m.put(new GuildData.Place(guild.id(), rank, rank.honor(guild.temper())));
			if (craft.isSecret()) m.showDen(guild.id());
			return null;
		});
		guild.secrets().subList(0, Math.min(rank.secrets(), guild.secrets().size())).forEach(secret -> GuildModule.teach(player, secret, guild));
		GuildModule.tell(player, "You are a " + rank.title() + " of " + guild.name() + " in " + GuildModule.townName(player.level(), chapter.houses().getFirst()).trim() + " now.");
		return true;
	}
}
