package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.creature.Crime;
import io.github.gwmandrona.dfworlds.creature.Reputation;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Inhabitants;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import java.util.Set;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;

/** Sets up what the test in a real client takes pictures of. */
public final class CivicScenes {
	private CivicScenes() {
	}

	/** A human town with a tavern above ground and a ruler who wants something. */
	private static Town town(ServerPlayer player) {
		ServerLevel level = player.level();
		StoryLevel story = StoryModule.storyOf(level).orElseThrow();
		return story.places().stream().filter(p -> !p.plan().underground()).flatMap(p -> Town.of(level, story, p.site().id()).stream())
			.filter(t -> !t.race().equals("GOBLIN") && Taverns.tavernOf(story, t.id()).isPresent() && !t.rulers().isEmpty()).findFirst().orElseThrow();
	}

	public static void enterTavern(ServerPlayer player) {
		StoryLevel.PlacedPlot tavern = Taverns.tavernOf(town(player).story(), town(player).id()).orElseThrow();
		move(player, tavern.at(1, 1, 3));
	}

	/** Far enough away for a performer to come. */
	public static void waitOutside(ServerPlayer player) {
		StoryLevel.PlacedPlot tavern = Taverns.tavernOf(town(player).story(), town(player).id()).orElseThrow();
		BlockPos door = tavern.at(0, 1, tavern.plot().depth() / 2 + 6);
		move(player, new BlockPos(door.getX(), town(player).story().dry().at(door.getX(), door.getZ()) + 1, door.getZ()));
	}

	private static void move(ServerPlayer player, BlockPos to) {
		player.teleportTo(player.level(), to.getX() + 0.5, to.getY(), to.getZ() + 0.5, Set.of(), 180, 5, true);
	}

	public static boolean hasPerformer(ServerPlayer player) {
		return performer(player) != null;
	}

	private static Villager performer(ServerPlayer player) {
		return player.level().getEntities(EntityTypes.VILLAGER, Taverns::isPerformer).stream().findFirst().orElse(null);
	}

	public static void talkToPerformer(ServerPlayer player) {
		use(player, performer(player));
	}

	/** Brings the ruler before the player. The player's client needs a moment to see them there. */
	public static void bringRuler(ServerPlayer player) {
		bring(player, ruler(player));
	}

	public static void bringPerformer(ServerPlayer player) {
		bring(player, performer(player));
	}

	private static Villager banker(ServerPlayer player) {
		return player.level().getEntities(EntityTypes.VILLAGER, Bankers::isBanker).stream().findFirst().orElse(null);
	}

	public static boolean hasBanker(ServerPlayer player) {
		return banker(player) != null;
	}

	/** Goes to where the banker stands. */
	public static void visitBanker(ServerPlayer player) {
		BlockPos post = banker(player).getHomePosition();
		StoryLevel.PlacedPlot hall = Traders.hallOf(town(player));
		if (hall == null) {
			player.teleportTo(player.level(), post.getX() + 0.5, post.getY(), post.getZ() + 2.5, Set.of(), 180, 5, true);
			return;
		}
		BlockPos before = hall.at(0, 1, -8);
		player.teleportTo(player.level(), before.getX() + 0.5, before.getY(), before.getZ() + 0.5, Set.of(),
			(float) Math.toDegrees(Math.atan2(before.getX() - post.getX(), post.getZ() - before.getZ())), 5, true);
	}

	public static void talkToBanker(ServerPlayer player) {
		use(player, banker(player));
	}

	private static void bring(ServerPlayer player, Villager someone) {
		someone.teleportTo(player.getX(), player.getY(), player.getZ() - 2.5);
	}

	public static void talkToRuler(ServerPlayer player) {
		use(player, ruler(player));
	}

	private static Villager ruler(ServerPlayer player) {
		HistoricalFigure ruler = town(player).rulers().getFirst();
		return player.level().getEntities(EntityTypes.VILLAGER, v -> Inhabitants.figureId(v) == ruler.id()).stream().findFirst().orElseThrow();
	}

	public static boolean rulerWants(ServerPlayer player) {
		Town town = town(player);
		return Nobles.open(town.level(), town.rulers().getFirst()) != null;
	}

	private static void use(ServerPlayer player, Entity entity) {
		UseEntityCallback.EVENT.invoker().interact(player, player.level(), InteractionHand.MAIN_HAND, entity, null);
	}

	public static void accuse(ServerPlayer player) {
		for (Reputation.Deed deed : new Reputation.Deed[] {Reputation.Deed.THEFT, Reputation.Deed.THEFT, Reputation.Deed.ASSAULT}) {
			Standing.change(player, town(player).civ(), deed.change());
			Crime.WITNESSED.invoker().seen(player, town(player).civ(), deed);
		}
	}

	public static boolean isWanted(ServerPlayer player) {
		return !Justice.docket(player, town(player).civ()).isClean();
	}

	public static int promises(ServerPlayer player) {
		return (int) CivicModule.promises(player, StoryModule.storyOf(player.level()).orElseThrow()).stream()
			.filter(p -> p.state() != AdventurerView.State.KEPT).count();
	}

	/** Begins to talk with the keeper of a guild's house, and says something. */
	public static void askKeeper(ServerPlayer player, net.minecraft.world.entity.npc.villager.Villager keeper, String id) {
		GuildKeepers.approach(player, keeper);
		GuildKeepers.reply(player, keeper, id);
	}
}
