package io.github.gwmandrona.dfworlds.story;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import io.github.gwmandrona.dfworlds.blight.Blight;
import io.github.gwmandrona.dfworlds.blight.CursedLands;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Loot;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.coin.Prices;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.NightDangers;
import io.github.gwmandrona.dfworlds.curse.Moon;
import io.github.gwmandrona.dfworlds.job.Job;
import io.github.gwmandrona.dfworlds.job.Jobs;
import io.github.gwmandrona.dfworlds.loot.Tier;
import io.github.gwmandrona.dfworlds.market.Want;
import io.github.gwmandrona.dfworlds.market.Ware;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.season.Season;
import io.github.gwmandrona.dfworlds.smithing.Trials;
import io.github.gwmandrona.dfworlds.travel.Journeys;
import io.github.gwmandrona.dfworlds.underworld.UnderworldModule;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;

/** /df story, quests, journal, realm, power, faith, learn, found, rod, order, news, accept, give, pass, raid, caravan, shortage, season, festival, mood, vampire, plot, wild, land, moon, underworld, coins, job, metals and loot. */
final class StoryCommands {
	@FunctionalInterface
	private interface Action {
		void run(StoryLevel story, ServerPlayer player) throws CommandSyntaxException;
	}

	private StoryCommands() {}

	static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("df")
			.then(Commands.literal("story").executes(c -> run(c, StoryCommands::story)))
			.then(Commands.literal("quests").executes(c -> run(c, StoryCommands::quests)))
			.then(Commands.literal("journal").executes(c -> run(c, StoryCommands::journal)))
			// Books of necromancy run this one.
			.then(Commands.literal("learn").executes(c -> run(c, Books::learn)))
			.then(Commands.literal("found").then(Commands.argument("name", StringArgument.greedyString()).executes(c -> run(c,
				(story, player) -> Founding.found(player, StringArgument.getString(c, "name"))))))
			.then(Commands.literal("retire").executes(c -> run(c, (story, player) -> player.sendSystemMessage(
				Component.literal("This character would settle down for good, and you would go on as someone new. To do it, type /df retire yes.")))).then(Commands.literal("yes")
				.executes(c -> run(c, (story, player) -> Legends.retire(player).ifPresent(problem -> player.sendSystemMessage(Component.literal(problem)))))))
			.then(Commands.literal("rod").executes(c -> run(c, (story, player) -> Marking.takeRod(player))))
			.then(Commands.literal("order").then(Commands.argument("what", StringArgument.greedyString()).executes(c -> run(c,
				(story, player) -> Marking.order(player, StringArgument.getString(c, "what"))))))
			.then(Commands.literal("realm").executes(c -> run(c, (story, player) -> StoryModule.livingOf(player.level()).orElseThrow().reigns().print(player)))
				.then(Commands.argument("order", StringArgument.greedyString()).executes(c -> run(c,
					(story, player) -> StoryModule.livingOf(player.level()).orElseThrow().reigns().act(player, StringArgument.getString(c, "order"))))))
			.then(Commands.literal("power").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.then(Commands.literal("land").executes(c -> run(c, (story, player) -> power(player, false))))
				.then(Commands.literal("throne").executes(c -> run(c, (story, player) -> power(player, true)))))
			.then(Commands.literal("coins").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.then(Commands.argument("silver", IntegerArgument.integer(1, 100_000)).executes(c -> run(c, (story, player) ->
					Money.give(player, Coins.silver(IntegerArgument.getInteger(c, "silver")))))))
			.then(jobs(Commands.literal("job").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))))
			.then(Commands.literal("metals").executes(c -> run(c, (story, player) -> Trials.print(player)))
				.then(Commands.literal("learn").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER))).executes(c -> run(c, (story, player) -> Trials.learn(player))))
				.then(Commands.literal("sample").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER))).executes(c -> run(c, (story, player) -> Trials.sample(player)))))
			.then(loot(Commands.literal("loot").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))))
			.then(Commands.literal("faith").executes(c -> run(c, (story, player) -> StoryModule.livingOf(player.level()).orElseThrow().creeds().print(player)))
				.then(faith("prophet")).then(faith("sermon")).then(faith("cult")).then(faith("rite")).then(faith("war"))
				.then(Commands.argument("action", StringArgument.greedyString()).executes(c -> run(c,
					(story, player) -> StoryModule.livingOf(player.level()).orElseThrow().creeds().act(player, StringArgument.getString(c, "action"))))))
			.then(Commands.literal("news").executes(c -> run(c, StoryCommands::news)))
			.then(Commands.literal("pass").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.then(Commands.argument("seasons", IntegerArgument.integer(1, 400)).executes(c -> run(c,
					(story, player) -> StoryModule.livingOf(player.level()).orElseThrow().passNow(IntegerArgument.getInteger(c, "seasons"))))))
			.then(Commands.literal("raid").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(c -> run(c, StoryCommands::raid)))
			.then(Commands.literal("caravan").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(c -> run(c, StoryCommands::caravan)))
			.then(Commands.literal("army").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(c -> run(c, (story, player) -> army(player, false))))
			.then(Commands.literal("battle").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(c -> run(c, (story, player) -> army(player, true))))
			.then(Commands.literal("shortage").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(c -> run(c, (story, player) -> shortage(story, player, Ware.FOOD)))
				.then(Commands.literal("food").executes(c -> run(c, (story, player) -> shortage(story, player, Ware.FOOD))))
				.then(Commands.literal("metal").executes(c -> run(c, (story, player) -> shortage(story, player, Ware.METAL)))))
			.then(seasons(Commands.literal("season").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))))
			.then(Commands.literal("festival").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(c -> run(c, StoryCommands::festival)))
			.then(Commands.literal("mood").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(c -> run(c, StoryCommands::mood)))
			.then(Commands.literal("vampire").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(c -> run(c, StoryCommands::vampire)))
			.then(Commands.literal("plot").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(c -> run(c, StoryCommands::plot)))
			.then(Commands.literal("wild").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.then(Commands.literal("beast").executes(c -> run(c, (story, player) -> wild(player, "beast"))))
				.then(Commands.literal("evil").executes(c -> run(c, (story, player) -> wild(player, "evil"))))
				.then(Commands.literal("heal").executes(c -> run(c, (story, player) -> wild(player, "heal"))))
				.then(Commands.literal("hunt").executes(c -> run(c, (story, player) -> hunt(player)))))
			.then(Commands.literal("land").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.then(land("rain", Blight.Kind.RAIN)).then(land("cloud", Blight.Kind.CLOUD)).then(land("dead", Blight.Kind.RISING)).then(land("stop", null)))
			.then(Commands.literal("night").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.then(night("troll")).then(night("bogeymen")).then(night("experiment")))
			.then(Commands.literal("moon").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(c -> run(c, (story, player) -> Journeys.passTime(player.level(), (int) Moon.untilFull(player.level().getDefaultClockTime())))))
			.then(Commands.literal("underworld").requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
				.executes(c -> run(c, StoryCommands::underworld)))
			.then(Commands.literal("give").then(Commands.argument("reply", StringArgument.greedyString()).executes(c -> run(c,
				(story, player) -> give(story, player, StringArgument.getString(c, "reply"))))))
			.then(Commands.literal("accept").then(Commands.argument("quest", StringArgument.greedyString()).executes(c -> run(c,
				(story, player) -> new Conversation(player.level(), story, player).accept(StringArgument.getString(c, "quest"))))))));
	}

	/** Such as /df job miner 35, for a master. */
	private static LiteralArgumentBuilder<CommandSourceStack> jobs(LiteralArgumentBuilder<CommandSourceStack> command) {
		for (Job job : Job.values()) {
			command.then(Commands.literal(job.name().toLowerCase(Locale.ROOT)).then(Commands.argument("good_work", IntegerArgument.integer(0, 1000)).executes(c -> run(c, (story, player) ->
				Jobs.practice(player, job, IntegerArgument.getInteger(c, "good_work"))))));
		}
		return command;
	}

	private static int run(CommandContext<CommandSourceStack> context, Action action) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		StoryLevel story = StoryModule.storyOf(player.level()).orElse(null);
		if (story == null) {
			context.getSource().sendFailure(Component.literal("This world was not made from a Dwarf Fortress export."));
			return 0;
		}
		action.run(story, player);
		return 1;
	}

	private static void story(StoryLevel story, ServerPlayer player) {
		StoryLevel.PlacedSite place = story.placeAt(player.getBlockX(), player.getBlockZ()).orElse(null);
		if (place == null) {
			player.sendSystemMessage(Component.literal("Nothing worth remembering happened here."));
			return;
		}
		player.sendSystemMessage(Component.literal(Names.title(place.site().name()) + ", " + Names.withArticle(place.site().type()))
			.withStyle(ChatFormatting.GOLD));
		player.sendSystemMessage(Component.literal(Discovery.standing(player.level(), story, place)));
		new Teller(story.history()).storyOf(place.site(), 6).forEach(line -> player.sendSystemMessage(Component.literal(line)));
	}

	private static void raid(StoryLevel story, ServerPlayer player) {
		boolean coming = story.placeAt(player.getBlockX(), player.getBlockZ())
			.map(place -> StoryModule.livingOf(player.level()).orElseThrow().raidNow(place.site().id())).orElse(false);
		if (!coming) player.sendSystemMessage(Component.literal("Nobody can attack here now. Stand in a town where people live."));
	}

	private static void caravan(StoryLevel story, ServerPlayer player) {
		boolean coming = StoryModule.livingOf(player.level()).orElseThrow().caravans().summon(player);
		player.sendSystemMessage(Component.literal(coming ? "A caravan is on its way here." : "No caravan can come here. It takes two towns nearby that trade, and a way over land."));
	}

	private static void army(ServerPlayer player, boolean battle) {
		boolean coming = StoryModule.livingOf(player.level()).orElseThrow().armies().summon(player, battle);
		player.sendSystemMessage(Component.literal(!coming ? "No army can come here. It takes the towns of two peoples nearby, a way over land, and raids turned on in the settings."
			: battle ? "Two armies are on their way here." : "An army is on its way here."));
	}

	private static void shortage(StoryLevel story, ServerPlayer player, Ware ware) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElseThrow();
		StoryLevel.PlacedSite place = story.placeAt(player.getBlockX(), player.getBlockZ()).orElse(null);
		boolean lacks = place != null && living.runShort(place.site().id(), ware);
		if (lacks) living.scarcity().learn(player, place.site().id());
		player.sendSystemMessage(Component.literal(lacks ? Want.inShort(living.shortageAt(place.site().id()).orElseThrow()) + ". Ask anyone here about it."
			: "Nothing can run short here. Stand in a town that is not yours and not held by goblins, and turn shortages on in the settings."));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> seasons(LiteralArgumentBuilder<CommandSourceStack> command) {
		for (Season season : Season.values()) command.then(Commands.literal(season.word()).executes(c -> run(c, (story, player) -> goTo(player, season))));
		return command;
	}

	/** Lets history go on until it is this time of the year. */
	private static void goTo(ServerPlayer player, Season season) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElseThrow();
		int missing = Math.floorMod(season.ordinal() - living.seasons(), 4);
		if (missing > 0) living.passNow(missing);
		boolean there = Season.of(living.seasons()) == season;
		player.sendSystemMessage(Component.literal(there ? "It is " + living.date() + "." : "History stands still here."));
	}

	private static void festival(StoryLevel story, ServerPlayer player) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElseThrow();
		String told = story.placeAt(player.getBlockX(), player.getBlockZ()).flatMap(place -> living.festivities().call(place.site().id()))
			.map(f -> Names.sentences("they celebrate " + f.within() + " here for a day. Go to the square, and ask anyone about it.")).orElse(
				"Nobody can celebrate here. Stand in a town of dwarves, humans or elves that has enough to eat, and turn festivals on in the settings.");
		player.sendSystemMessage(Component.literal(told));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> night(String what) {
		return Commands.literal(what).executes(c -> run(c, (story, player) -> {
			if (what.equals("bogeymen")) NightDangers.warn(player);
			else player.sendSystemMessage(Component.literal(StoryModule.livingOf(player.level()).orElseThrow().nights().tryOut(player, what)));
		}));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> faith(String what) {
		return Commands.literal(what).requires(Commands.hasPermission(new PermissionCheck.Require(Permissions.COMMANDS_GAMEMASTER)))
			.executes(c -> run(c, (story, player) -> player.sendSystemMessage(Component.literal(StoryModule.livingOf(player.level()).orElseThrow().creeds().tryOut(player, what)))));
	}

	private static void power(ServerPlayer player, boolean throne) {
		boolean given = StoryModule.livingOf(player.level()).orElseThrow().reigns().raise(player, throne);
		player.sendSystemMessage(Component.literal(given ? "Open your journal and click Realm, or type /df realm."
			: "That cannot be given here. Stand in a town of a people that you do not rule yet, and leave the service of any other."));
	}

	private static void mood(StoryLevel story, ServerPlayer player) {
		boolean struck = story.placeAt(player.getBlockX(), player.getBlockZ())
			.map(place -> StoryModule.livingOf(player.level()).orElseThrow().moods().strike(place)).orElse(false);
		if (!struck) player.sendSystemMessage(Component.literal("Nobody can be struck now. Stand in a town where named people live, and wait for any other mood to end."));
	}

	private static void vampire(StoryLevel story, ServerPlayer player) {
		boolean hunting = story.placeAt(player.getBlockX(), player.getBlockZ())
			.map(place -> StoryModule.livingOf(player.level()).orElseThrow().vampires().hunt(place)).orElse(false);
		player.sendSystemMessage(Component.literal(hunting ? "Someone here is not who they seem. They will hunt at night."
			: "No vampire can hunt here now. Stand in a town where at least " + Vampires.FEWEST_PEOPLE + " grown people with names live, and wait for any other hunt to end."));
	}

	private static void plot(StoryLevel story, ServerPlayer player) {
		if (!StoryModule.livingOf(player.level()).orElseThrow().intrigues().strikeNear(player)) {
			player.sendSystemMessage(Component.literal("No villain can strike now. Turn villains on in the settings, end the trail you follow, and stand near a town."));
		}
	}

	private static void wild(ServerPlayer player, String how) {
		boolean changed = StoryModule.livingOf(player.level()).orElseThrow().wilds().shiftHere(player, how);
		player.sendSystemMessage(Component.literal(changed ? "The land changes. Walk away and come back, or watch it happen." : switch (how) {
			case "beast" -> "No beast can take this land. One has it already, or this world has none left.";
			case "evil" -> "This land cannot turn evil. It is evil already, or no necromancer in a tower and no open way to the underworld is left to cause it.";
			default -> "This land is not evil.";
		}));
	}

	/** Has a cursed land show what it can do, after a short warning. */
	private static LiteralArgumentBuilder<CommandSourceStack> land(String name, Blight.Kind kind) {
		return Commands.literal(name).executes(c -> run(c, (story, player) -> {
			String problem = CursedLands.call(player, kind, 100);
			if (problem != null) player.sendSystemMessage(Component.literal(problem));
		}));
	}

	private static void hunt(ServerPlayer player) {
		if (!StoryModule.livingOf(player.level()).orElseThrow().wilds().prowler().set(player)) {
			player.sendSystemMessage(Component.literal("No beast hunts here, or one is out already. Try /df wild beast first."));
		}
	}

	private static void underworld(StoryLevel story, ServerPlayer player) {
		if (!UnderworldModule.openNear(player)) {
			player.sendSystemMessage(Component.literal("There is no closed spire of deep metal near here. Try some hundred blocks further on."));
		}
	}

	/** For players whose game lacks the conversation screen. */
	private static void give(StoryLevel story, ServerPlayer player, String reply) {
		for (Entity near : player.level().getEntities(player, player.getBoundingBox().inflate(Listening.TALKING_DISTANCE))) {
			if (reply.startsWith("army.") && StoryModule.livingOf(player.level()).orElseThrow().armies().replied(player, near, reply)) return;
			HistoricalFigure figure = story.world().figure(Inhabitants.figureId(near));
			Moods moods = StoryModule.livingOf(player.level()).orElseThrow().moods();
			if (figure != null && reply.startsWith(Moods.GIVE) && moods.talk(player, figure).isPresent()) {
				StoryModule.reply(player, near, reply);
				return;
			}
		}
	}

	private static void news(StoryLevel story, ServerPlayer player) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElseThrow();
		player.sendSystemMessage(Component.literal(living.date()).withStyle(ChatFormatting.GOLD));
		Teller teller = new Teller(story.history());
		// Only what the player has heard. The rest is for the people they meet.
		List<Integer> known = List.copyOf(StoryData.of(player.level()).journal(player.getUUID()).knownEvents());
		List<String> lines = living.since().stream().filter(e -> known.contains(e.id())).flatMap(e -> teller.tell(e).stream()).toList();
		if (lines.isEmpty()) player.sendSystemMessage(Component.literal("You have heard no news yet. Ask the people you meet."));
		lines.subList(Math.max(0, lines.size() - 8), lines.size()).forEach(line -> player.sendSystemMessage(Component.literal(line)));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> loot(LiteralArgumentBuilder<CommandSourceStack> command) {
		for (Tier tier : Tier.values()) command.then(Commands.literal(tier.name().toLowerCase(Locale.ROOT)).executes(c -> run(c, (story, player) -> Loot.tryOut(player, tier))));
		return command;
	}

	private static void quests(StoryLevel story, ServerPlayer player) {
		List<String> accepted = List.copyOf(StoryData.of(player.level()).journal(player.getUUID()).accepted());
		if (accepted.isEmpty()) {
			player.sendSystemMessage(Component.literal("You have made no promises. Talk to people in the towns."));
			return;
		}
		Conversation conversation = new Conversation(player.level(), story, player);
		List<Deed> deeds = StoryData.of(player.level()).deeds();
		for (String key : accepted) {
			story.quest(key).ifPresent(quest -> {
				boolean done = deeds.stream().anyMatch(d -> d.subjectId() == quest.targetId() && d.kind() == Deed.Kind.SLEW);
				String next = done ? "Return to " + story.history().siteName(quest.giverSiteId()) + "." : conversation.direction(quest);
				player.sendSystemMessage(Component.literal(quest.title() + ". " + next + " Pay: " + Coins.silverWords(Prices.quest(quest.renown())) + "."));
			});
		}
	}

	private static void journal(StoryLevel story, ServerPlayer player) {
		ItemStack book = Discovery.journal(player.level(), story, player);
		if (!player.addItem(book)) player.spawnAtLocation(player.level(), book);
	}
}
