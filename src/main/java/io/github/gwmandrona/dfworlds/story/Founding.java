package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.embark.Origins;
import io.github.gwmandrona.dfworlds.fortress.Growth;
import io.github.gwmandrona.dfworlds.fortress.Job;
import io.github.gwmandrona.dfworlds.geo.WorldScale;
import io.github.gwmandrona.dfworlds.living.Chronicler;
import io.github.gwmandrona.dfworlds.model.Entity;
import io.github.gwmandrona.dfworlds.ui.FortressPayloads;
import java.util.Comparator;
import java.util.Optional;
import java.util.Random;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

/** Lets a player found a place of their own: beds and a bell in the wild, and a name. */
final class Founding {
	/** Beds this far from the bell count. */
	private static final int REACH = 32;
	/** Blocks between two places. */
	private static final int APART = 32;
	/** How far away a player can be from the bell they name a place by. */
	private static final double HANDS = 12;
	private static final int NAMES = 6;

	private Founding() {
	}

	static void init() {
		FortressPayloads.register();
		ServerPlayNetworking.registerGlobalReceiver(FortressPayloads.Found.TYPE, (found, context) -> found(context.player(), found.bell(), found.name()));
		ServerPlayNetworking.registerGlobalReceiver(FortressPayloads.Ask.TYPE, (ask, context) -> show(context.player()));
		ServerPlayNetworking.registerGlobalReceiver(FortressPayloads.EndDeal.TYPE, (end, context) -> {
			StoryModule.livingOf(context.player().level()).ifPresent(living -> living.forts().commandedAt(context.player()).ifPresent(fort -> living.forts().bargains().end(fort, end.deal())));
			show(context.player());
		});
		ServerPlayNetworking.registerGlobalReceiver(FortressPayloads.Assign.TYPE, (assign, context) -> {
			if (assign.job() < 0 || assign.job() >= Job.values().length) return;
			StoryModule.livingOf(context.player().level()).ifPresent(living -> living.forts().assign(context.player(), assign.figureId(), Job.values()[assign.job()]));
			show(context.player());
		});
	}

	/** Sends the page about the player's fortress. */
	static void show(ServerPlayer player) {
		StoryModule.livingOf(player.level()).ifPresent(living ->
			ServerPlayNetworking.send(player, new FortressPayloads.Show(living.forts().view(player))));
	}

	/** Someone rang a bell that is in no ruin. */
	static void ring(ServerPlayer player, BlockPos bell) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElse(null);
		if (living == null || living.story().placeAt(bell.getX(), bell.getZ()).isPresent()) return;
		String problem = problem(player, living, bell).orElse(null);
		if (problem != null) {
			player.sendOverlayMessage(Component.literal(problem));
			return;
		}
		Entity people = peopleFor(player, living.story(), bell).orElseThrow();
		int settlers = settlers(player.level(), bell);
		if (!ServerPlayNetworking.canSend(player, FortressPayloads.Offer.TYPE)) {
			player.sendSystemMessage(Component.literal("People would come to live here. Give the place a name with /df found <name>."));
			return;
		}
		ServerPlayNetworking.send(player, new FortressPayloads.Offer(bell, Names.people(people.race()) + " of " + Names.title(people.name()), settlers,
			Chronicler.placeNames(NAMES, new Random(player.getRandom().nextLong())).stream().map(Names::title).toList()));
	}

	/** Gives false if nothing was founded. The player is told why. */
	static boolean found(ServerPlayer player, BlockPos bell, String name) {
		LivingWorld living = StoryModule.livingOf(player.level()).orElse(null);
		if (living == null || !player.isAlive() || !player.blockPosition().closerThan(bell, HANDS) || !player.level().getBlockState(bell).is(Blocks.BELL)) return false;
		String chosen = tidy(name);
		String problem = chosen.isEmpty() ? "A place needs a name, made of letters."
			: living.story().world().sites().stream().anyMatch(s -> s.name().equalsIgnoreCase(chosen)) ? "There is already a place called " + Names.title(chosen) + "."
			: problem(player, living, bell).orElse(null);
		if (problem != null) {
			player.sendSystemMessage(Component.literal(problem));
			return false;
		}
		living.found(player, chosen, peopleFor(player, living.story(), bell).orElseThrow().id(), bell, settlers(player.level(), bell));
		return true;
	}

	/** For the command. */
	static void found(ServerPlayer player, String name) {
		for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(player.blockPosition(), 6, 4, 6)) {
			if (!player.level().getBlockState(pos).is(Blocks.BELL)) continue;
			found(player, pos.immutable(), name);
			return;
		}
		player.sendSystemMessage(Component.literal("Stand beside a bell to found a place."));
	}

	/** Keeps letters, and what can stand between two of them. */
	private static String tidy(String name) {
		String letters = name.replaceAll("[^\\p{L}' -]", "").replaceAll("\\s+", " ").strip();
		return letters.chars().noneMatch(Character::isLetter) ? "" : letters.substring(0, Math.min(letters.length(), FortressPayloads.LONGEST_NAME)).strip();
	}

	private static int settlers(ServerLevel level, BlockPos bell) { return Math.min(Forts.beds(level, bell, REACH), Growth.FIRST_WAVE); }

	/** What stands in the way of a new place here. */
	static Optional<String> problem(ServerPlayer player, LivingWorld living, BlockPos bell) {
		int beds = Forts.beds(player.level(), bell, REACH);
		if (beds < Growth.FOUNDING_BEDS) {
			return Optional.of("With " + Growth.FOUNDING_BEDS + " beds near this bell, people would come to live here. " + (beds == 0 ? "There are none yet." : "There " + (beds == 1 ? "is 1." : "are " + beds + ".")));
		}
		if (!living.canGoOn()) return Optional.of("History stands still in this world, so nobody would come. Export it with DFHack to change that.");
		StoryLevel story = living.story();
		StoryLevel.PlacedSite near = story.places().stream().filter(p -> p.distance(bell.getX(), bell.getZ()) < p.plan().radius() + StoryLevel.FOUNDED_RADIUS + APART)
			.min(Comparator.comparingInt(p -> p.distance(bell.getX(), bell.getZ()))).orElse(null);
		if (near != null) return Optional.of("This is too close to " + Names.title(near.site().name()) + ". Move further away.");
		WorldScale scale = WorldScale.of(story.world());
		int width = scale.widthTiles() * scale.blocksPerTile(), height = scale.heightTiles() * scale.blocksPerTile();
		int west = scale.blockX(0), north = scale.blockZ(0), edge = StoryLevel.FOUNDED_RADIUS;
		if (bell.getX() < west + edge || bell.getZ() < north + edge || bell.getX() >= west + width - edge || bell.getZ() >= north + height - edge) {
			return Optional.of("Nobody would find their way here, beyond the edge of the map.");
		}
		return peopleFor(player, story, bell).isEmpty() ? Optional.of("There is no people left in this world that would follow you.") : Optional.empty();
	}

	/** The player's own people if they still have a town, and else the nearest that has nothing against the player. */
	private static Optional<Entity> peopleFor(ServerPlayer player, StoryLevel story, BlockPos bell) {
		int own = Origins.of(player).map(Origins.Origin::civId).orElse(-1);
		return story.places().stream().filter(p -> p.plan().fate().kind() == SiteFate.Kind.STANDING && !Outlaws.isCamp(p.site()))
			.sorted(Comparator.comparingInt(p -> p.distance(bell.getX(), bell.getZ())))
			.flatMap(p -> story.history().entity(Goods.civilizationOf(story.history(), p.site())).stream())
			.filter(e -> e.type().equals("civilization") && !e.race().equalsIgnoreCase("GOBLIN") && !e.race().equalsIgnoreCase("KOBOLD") && !Standing.isEnemy(player, e.id()))
			.min(Comparator.comparing(e -> e.id() != own));
	}
}
