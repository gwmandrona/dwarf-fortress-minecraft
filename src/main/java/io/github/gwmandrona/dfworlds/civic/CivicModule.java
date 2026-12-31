package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.story.Compass;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.Property;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.StoryModule;
import io.github.gwmandrona.dfworlds.ui.AdventurerView;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.villager.Villager;

/** Life in the towns: taverns, justice, and the whims of rulers. Called once when the mod starts. */
public final class CivicModule {
	private static final int SECOND = 20;
	private static final String MATTERS = "civic.matters";

	private CivicModule() {
	}

	public static void init() {
		Drinking.init();
		Justice.init();
		Traders.init();
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (!(player instanceof ServerPlayer visitor) || hand != InteractionHand.MAIN_HAND || !(entity instanceof Villager villager) || !villager.isAlive()
				|| StoryModule.storyOf(visitor.level()).isEmpty()) {
				return InteractionResult.PASS;
			}
			if (Taverns.isPerformer(villager)) {
				Taverns.approach(visitor, villager);
				return InteractionResult.SUCCESS;
			}
			if (Apothecaries.isApothecary(villager)) {
				Apothecaries.approach(visitor, villager);
				return InteractionResult.SUCCESS;
			}
			if (Carvers.isCarver(villager)) {
				Carvers.approach(visitor, villager);
				return InteractionResult.SUCCESS;
			}
			if (GuildKeepers.isKeeper(villager)) {
				GuildKeepers.approach(visitor, villager);
				return InteractionResult.SUCCESS;
			}
			if (Cooks.isCook(villager)) {
				Cooks.approach(visitor, villager);
				return InteractionResult.SUCCESS;
			}
			if (Bankers.isBanker(villager)) {
				Bankers.approach(visitor, villager);
				return InteractionResult.SUCCESS;
			}
			if (Traders.isTrader(villager)) {
				Traders.approach(visitor, villager);
				return InteractionResult.SUCCESS;
			}
			Taverns.stock(visitor, villager);
			return InteractionResult.PASS;
		});
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			Taverns.perform(level);
			if (level.getGameTime() % SECOND != 0 || level.players().isEmpty()) {
				return;
			}
			StoryModule.storyOf(level).ifPresent(story -> {
				Set<Integer> visited = new HashSet<>();
				for (ServerPlayer player : List.copyOf(level.players())) {
					Nobles.collect(player, story);
					Town.at(player, story).ifPresent(town -> {
						Nobles.cry(player, town);
						if (visited.add(town.id())) {
							Taverns.visit(player, town);
							Bankers.visit(town);
							Apothecaries.visit(town);
							Carvers.visit(town);
							GuildKeepers.visit(town);
							Cooks.visit(town);
							Traders.visit(town);
						}
					});
				}
			});
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Nobles.forget(handler.player.getUUID()));
	}

	/** Called every tick after someone has decided where to go, and before they move. */
	public static void guide(Mob mob) {
		if (mob instanceof Villager keeper && (Traders.isTrader(keeper) || Bankers.isBanker(keeper) || Apothecaries.isApothecary(keeper) || Carvers.isCarver(keeper) || Cooks.isCook(keeper) || GuildKeepers.isKeeper(keeper))) {
			Traders.guide(keeper);
		}
	}

	/** True for those who sing in taverns, trade in halls, keep a bank or the house of a guild, or teach alchemy, runes or cooking, and have no small talk. */
	public static boolean isPerformer(Entity someone) {
		return Taverns.isPerformer(someone) || Bankers.isBanker(someone) || Apothecaries.isApothecary(someone) || Carvers.isCarver(someone) || Cooks.isCook(someone) || GuildKeepers.isKeeper(someone) || Traders.isTrader(someone);
	}

	/** What the player can say to this person about matters of their town. At most one reply, so that the usual ones still fit beside it. */
	public static List<TalkView.Reply> replies(ServerPlayer player, StoryLevel story, HistoricalFigure speaker, int home) {
		List<TalkView.Reply> matters = Town.of(player.level(), story, home).map(town -> matters(player, town, speaker)).orElse(List.of());
		return matters.size() > 1 ? List.of(new TalkView.Reply(MATTERS, "I am here on town matters.")) : matters;
	}

	/** Even enemies can turn themselves in. */
	static List<TalkView.Reply> matters(ServerPlayer player, Town town, HistoricalFigure speaker) {
		List<TalkView.Reply> replies = new ArrayList<>();
		if (!Standing.isEnemy(player, town.civ())) {
			replies.addAll(Nobles.replies(player, town, speaker));
			replies.addAll(Property.replies(player, town, speaker));
		}
		replies.addAll(Justice.replies(player, town, speaker));
		return replies;
	}

	/** Null if the reply is about something else. The id comes from the client, so nothing about it is certain. */
	public static Answer answer(ServerPlayer player, StoryLevel story, HistoricalFigure speaker, int home, String id) {
		Town town = id.startsWith("civic.") ? Town.of(player.level(), story, home).orElse(null) : null;
		if (town == null) {
			return null;
		}
		if (id.equals(MATTERS)) {
			return new Answer("Go on, then. What is it?", matters(player, town, speaker));
		}
		Answer justice = Justice.answer(player, town, speaker, id);
		if (justice != null || Standing.isEnemy(player, town.civ())) {
			return justice;
		}
		Answer land = Property.answer(player, town, speaker, id);
		return land != null ? land : Nobles.answer(player, town, speaker, id);
	}

	/** Handles what a player says to someone who works in a tavern or a bank. False if this is not one of them. */
	public static boolean replied(ServerPlayer player, Entity speaker, String id) {
		if (Bankers.isBanker(speaker)) {
			Bankers.reply(player, (Villager) speaker, id);
			return true;
		}
		if (Apothecaries.isApothecary(speaker)) {
			Apothecaries.reply(player, (Villager) speaker, id);
			return true;
		}
		if (Carvers.isCarver(speaker)) {
			Carvers.reply(player, (Villager) speaker, id);
			return true;
		}
		if (GuildKeepers.isKeeper(speaker)) {
			GuildKeepers.reply(player, (Villager) speaker, id);
			return true;
		}
		if (Cooks.isCook(speaker)) {
			Cooks.reply(player, (Villager) speaker, id);
			return true;
		}
		if (!Taverns.isPerformer(speaker)) {
			return false;
		}
		Taverns.reply(player, (Villager) speaker, id);
		return true;
	}

	/** For the journal: what is known of a town the player has been to. */
	public static List<String> describe(ServerPlayer player, StoryLevel story, StoryLevel.PlacedSite place) {
		Town town = Town.of(player.level(), story, place.site().id()).orElse(null);
		if (town == null) {
			return List.of();
		}
		List<String> lines = new ArrayList<>(Nobles.describe(town));
		lines.addAll(Justice.describe(player, town.civ()));
		return lines;
	}

	/** What these people would arrest the player for, such as "theft (2)", or an empty string. */
	public static String wantedFor(ServerPlayer player, int civ) {
		return Justice.docket(player, civ).describe();
	}

	/** For the journal: demands the player has promised to meet. */
	public static List<AdventurerView.Promise> promises(ServerPlayer player, StoryLevel story) {
		List<AdventurerView.Promise> promises = new ArrayList<>();
		forPromised(player.level(), story, CivicData.of(player).promised(), (ruler, demand, town) -> {
			boolean ready = Purse.count(player, Purse.item(demand.item())) >= demand.count();
			int dx = town.place().centerX() - player.getBlockX(), dz = town.place().centerZ() - player.getBlockZ();
			String things = Purse.describe(demand);
			promises.add(new AdventurerView.Promise("Bring " + things, story.history().figureName(ruler.id()), Names.title(town.place().site().name()),
				"I want " + things + " " + demand.timeLeft(Faith.day(player.level())) + ". I pay " + Coins.silverWords(demand.reward()) + ".",
				ready ? AdventurerView.State.RETURN : AdventurerView.State.OPEN, town.id(), Compass.describe(dx, dz)));
		});
		return promises;
	}

	/** Rulers who wait for something a player promised them. History should leave them and their towns alone. */
	public static void eachCreditor(ServerLevel level, StoryLevel story, Consumer<HistoricalFigure> action) {
		forPromised(level, story, CivicData.of(level).promised(), (ruler, demand, town) -> action.accept(ruler));
	}

	private interface Promised {
		void accept(HistoricalFigure ruler, Demand demand, Town town);
	}

	private static void forPromised(ServerLevel level, StoryLevel story, Set<String> keys, Promised action) {
		for (String key : keys) {
			HistoricalFigure ruler = story.world().figure(Demand.rulerOf(key));
			Demand demand = ruler == null ? null : Demand.of(key, ruler.race());
			if (demand != null) {
				Nobles.homeOf(level, story, ruler).ifPresent(town -> action.accept(ruler, demand, town));
			}
		}
	}
}
