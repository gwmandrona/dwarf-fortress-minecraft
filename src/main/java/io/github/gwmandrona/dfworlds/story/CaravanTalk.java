package io.github.gwmandrona.dfworlds.story;

import io.github.gwmandrona.dfworlds.caravan.Road;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Market;
import io.github.gwmandrona.dfworlds.creature.Companions;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.fortress.Deal;
import io.github.gwmandrona.dfworlds.model.HistoricalFigure;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.trading.MerchantOffer;

/** What the leader of a caravan has to say. */
final class CaravanTalk {
	static final String TRADE = "caravan.trade", NEWS = "caravan.news", ROAD = "caravan.road", WORK = "caravan.work", GUARD = "caravan.guard",
		ROB = "caravan.rob", ROB_NOW = "caravan.rob_now", BACK = "caravan.back", DEAL = "caravan.deal", AGREE = "caravan.agree.";
	/** Closer than this to the goal, nobody needs another guard. */
	private static final int ALMOST_THERE = 150;
	/** So many guards give in to one player. Each companion scares another one. */
	private static final int SCARED = 1;
	private static final double WITH_ME = 24;
	private static final TalkView.Reply FAREWELL = new TalkView.Reply(TalkView.FAREWELL, "Farewell.");

	private final Caravans caravans;
	private final ServerLevel level;
	private final StoryLevel story;
	private final ServerPlayer player;
	private final Train train;
	private final CaravanData.Caravan caravan;
	private final WanderingTrader trader;
	private final boolean hasScreen;

	CaravanTalk(Caravans caravans, ServerLevel level, StoryLevel story, ServerPlayer player, Train train) {
		this.caravans = caravans;
		this.level = level;
		this.story = story;
		this.player = player;
		this.train = train;
		caravan = train.caravan;
		trader = train.trader();
		hasScreen = ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE);
	}

	/** @param toTrade true to get to the point at once */
	void talk(boolean toTrade) {
		if (train.isFighting()) {
			player.sendOverlayMessage(Component.literal("There is no time to talk!"));
			return;
		}
		if (isEnemy()) {
			say("We do not deal with enemies of our people. Let us pass.", List.of(new TalkView.Reply(ROB, "Hand over your goods."), FAREWELL));
			return;
		}
		caravans.traderOf(caravan).ifPresent(figure -> new PersonalTalk(level, story, player).meet(figure));
		if (toTrade) {
			trade();
			return;
		}
		String from = caravans.nameOf(caravan.from()), goal = caravans.nameOf(caravan.goal());
		String words = caravan.isResting() && caravan.homeward ? "We are home at last. Have a look, before I put the rest away."
			: caravan.isResting() ? "We came all the way from " + from + ". Have a look at what we brought."
			: caravan.hired.containsKey(player.getUUID()) ? "Good to have you with us. " + left()
			: "Well met! We bring goods from " + from + " to " + goal + ". There is time for a trade, if you like.";
		say(words, usual());
		if (!hasScreen) trade();
	}

	void reply(String id) {
		if (train.isFighting()) {
			Listening.end(player);
			return;
		}
		boolean enemy = isEnemy();
		if (id.equals(ROB)) {
			say("You would rob us? Think again.", List.of(new TalkView.Reply(ROB_NOW, "Your goods, or your life."),
				enemy ? FAREWELL : new TalkView.Reply(BACK, "Only a joke. Never mind.")));
		} else if (id.equals(ROB_NOW)) {
			rob();
		} else if (enemy) {
			Listening.end(player);
		} else if (id.equals(TRADE)) {
			trade();
		} else if (id.equals(BACK)) {
			say("If you say so. What can I do for you?", usual());
		} else if (id.equals(NEWS)) {
			say(new Conversation(level, story, player).news(caravan.from()), usual());
		} else if (id.equals(ROAD)) {
			say(road(), usual());
		} else if (id.equals(DEAL)) {
			offerDeals();
		} else if (id.startsWith(AGREE)) {
			agree(id.substring(AGREE.length()));
		} else if (id.equals(WORK) && canHire()) {
			say("The roads are not safe, and I would sleep better with one more blade beside us. Walk with us to " + caravans.nameOf(goalOfWork())
				+ ", and I will pay you " + Coins.silverWords(Caravans.payFor(caravan)) + " when we get there." + (caravan.isResting() ? " We leave in " + minutes(caravan.rest) + "." : ""),
				List.of(new TalkView.Reply(GUARD, "You have my word."), new TalkView.Reply(BACK, "Not today.")));
		} else if (id.equals(GUARD) && canHire()) {
			caravans.hire(caravan, player);
			say("Then stay close, and keep your eyes open." + (caravan.isResting() ? " We leave in " + minutes(caravan.rest) + "." : ""), usual());
		}
	}

	private boolean isEnemy() { return Standing.isEnemy(player, caravan.civ); }

	private boolean canHire() {
		return !caravan.hired.containsKey(player.getUUID()) && (caravan.isResting() ? !caravan.homeward : caravan.left() > ALMOST_THERE);
	}

	/** Where the next stretch of the way ends. */
	private int goalOfWork() { return caravan.isResting() ? caravan.home : caravan.goal(); }

	private List<TalkView.Reply> usual() {
		List<TalkView.Reply> replies = new ArrayList<>(List.of(new TalkView.Reply(TRADE, "Show me your goods."),
			new TalkView.Reply(NEWS, "What news from " + caravans.nameOf(caravan.from()) + "?"), new TalkView.Reply(ROAD, "How is the road?")));
		if (fort() != null) replies.add(new TalkView.Reply(DEAL, "Let us make a deal for every visit."));
		if (canHire()) replies.add(new TalkView.Reply(WORK, "Do you need another guard?"));
		replies.add(new TalkView.Reply(ROB, "Hand over your goods."));
		replies.add(FAREWELL);
		return replies;
	}

	/** The fortress they are visiting, if it is this player's. */
	private FortData.Fort fort() { return bargains().fortFor(player, caravan); }

	private Bargains bargains() { return StoryModule.livingOf(level).orElseThrow().forts().bargains(); }

	private void offerDeals() {
		FortData.Fort fort = fort();
		if (fort == null) return;
		if (fort.deals.size() >= Bargains.most(fort)) {
			say("You have " + fort.deals.size() + " deals already, and nobody trusts a place like this with more." + (fort.noble == null ? " It would be different if a noble spoke for you." : "")
				+ " You can end one in your journal.", usual());
			return;
		}
		List<Deal> offers = bargains().offers(fort, caravan);
		if (offers.isEmpty()) {
			say("I have nothing more to offer you today.", usual());
			return;
		}
		List<TalkView.Reply> replies = new ArrayList<>();
		for (Deal offer : offers) replies.add(new TalkView.Reply(AGREE + offer.given() + "/" + offer.gotten(), Bargains.describe(offer) + "."));
		replies.add(new TalkView.Reply(BACK, "None of these."));
		say("Every time we come, your people give us one thing from your stores, and we leave another there. It is cheaper than at the stall. What will it be?", replies);
	}

	/** The id comes from the client, so nothing about it is certain. */
	private void agree(String goods) {
		FortData.Fort fort = fort();
		if (fort == null) return;
		Deal deal = bargains().offers(fort, caravan).stream().filter(o -> goods.equals(o.given() + "/" + o.gotten())).findFirst().orElse(null);
		if (deal != null && bargains().agree(fort, caravan, deal)) say("Agreed: " + Bargains.describe(deal) + ". If you have the goods here, we can start today. We leave in " + minutes(caravan.rest) + ".", usual());
		else offerDeals();
	}

	private String road() {
		if (caravan.isResting()) {
			return caravan.homeward ? "Long, and I am glad it is behind us." : "It was long. We rest here for " + minutes(caravan.rest) + " more, and then we go home to " + caravans.nameOf(caravan.home) + ".";
		}
		Road.Point goal = caravan.way.points().getLast();
		return caravans.nameOf(caravan.goal()) + " is " + Compass.describe(goal.x() - player.getBlockX(), goal.z() - player.getBlockZ()) + ". " + left()
			+ (train.guards().size() < 2 ? " We lost good people on the way." : "");
	}

	private String left() { return "We should be there in " + minutes((int) (caravan.left() / Caravans.SPEED)) + "."; }

	private static String minutes(int ticks) {
		int minutes = Math.round(ticks / 1200f);
		return minutes < 1 ? "a moment" : minutes == 1 ? "a minute" : minutes + " minutes";
	}

	private void trade() {
		Listening.end(player);
		Market.mint(trader.getOffers());
		trader.getOffers().forEach(MerchantOffer::resetSpecialPriceDiff);
		Market.glut(player, trader.getOffers());
		EverydaySkills.discount(player, trader.getOffers());
		int here = caravan.isResting() && !caravan.homeward ? caravan.market : caravan.home;
		StoryModule.livingOf(level).ifPresent(living -> living.scarcity().price(trader.getOffers(), here, caravan.home));
		trader.setTradingPlayer(player);
		trader.openTradingScreen(player, trader.getDisplayName(), 1);
	}

	/** They only give in if they would lose. */
	private void rob() {
		Listening.end(player);
		long friends = Companions.partyOf(player).stream().filter(m -> m.body() != null && m.body().isAlive() && m.body().distanceTo(player) < WITH_ME).count();
		if (train.guards().size() > SCARED + friends) {
			player.sendSystemMessage(line("Never! Guards, to me!"));
			train.fightBack(player);
			return;
		}
		player.sendSystemMessage(line("Take it, then. Everyone will hear of this."));
		caravans.rob(caravan, player);
	}

	private Component line(String words) {
		return Component.literal(caravans.traderName(caravan) + ": ").withStyle(ChatFormatting.YELLOW).append(Component.literal(words).withStyle(ChatFormatting.WHITE));
	}

	private void say(String words, List<TalkView.Reply> replies) {
		Listening.begin(player, trader, hasScreen);
		if (!hasScreen) {
			player.sendSystemMessage(line(words));
			return;
		}
		String name = caravans.traderOf(caravan).map(HistoricalFigure::name).map(Names::title).orElse("Trader");
		ServerPlayNetworking.send(player, new Payloads.Talk(new TalkView(trader.getId(), name, "trader of " + caravans.nameOf(caravan.home), words, replies)));
	}
}
