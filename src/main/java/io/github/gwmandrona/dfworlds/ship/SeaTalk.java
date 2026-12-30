package io.github.gwmandrona.dfworlds.ship;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Market;
import io.github.gwmandrona.dfworlds.creature.EverydaySkills;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.story.Ports;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.item.trading.MerchantOffer;

/** A conversation with the captain of a trading ship. */
public final class SeaTalk {
	private static final String TRADE = "sea.trade", NEWS = "sea.news", ALONG = "sea.along", WORK = "sea.work", GUARD = "sea.guard", ROB = "sea.rob", ROB_NOW = "sea.rob_now", BACK = "sea.back";
	private static final TalkView.Reply FAREWELL = new TalkView.Reply(TalkView.FAREWELL, "Farewell.");
	/** So many sailors give in to one player. Each companion scares another one. */
	private static final int SCARED = 1;

	private final SeaTrade trade;
	private final Crew crew;
	private final Voyage voyage;
	private final ServerPlayer player;
	private final Ports ports;
	private final boolean hasScreen;

	SeaTalk(SeaTrade trade, Crew crew, ServerPlayer player) {
		this.trade = trade;
		this.crew = crew;
		this.player = player;
		voyage = crew.voyage;
		ports = trade.ports().orElseThrow();
		hasScreen = ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE);
	}

	/** Returns false if the speaker is no captain. */
	public static boolean replied(ServerPlayer player, Entity speaker, String reply) {
		SeaTrade trade = SeaTrade.of(player.level());
		Crew crew = trade.crewOf(speaker).orElse(null);
		if (crew == null) return false;
		new SeaTalk(trade, crew, player).reply(reply);
		return true;
	}

	void talk() {
		if (crew.robbed) {
			say("You have what you wanted. Leave us in peace.", List.of(FAREWELL));
		} else if (crew.isAtWar()) {
			player.sendOverlayMessage(Component.literal("There is no time to talk!"));
		} else if (Standing.isEnemy(player, voyage.civ)) {
			say("We do not deal with enemies of our people. Off my ship.", List.of(new TalkView.Reply(ROB, "Your cargo is mine now."), FAREWELL));
		} else if (player.isShiftKeyDown() || !hasScreen) {
			trade();
		} else {
			String from = ports.nameOf(voyage.from()), goal = ports.nameOf(voyage.goal());
			say(voyage.hired.containsKey(player.getUUID()) ? "Good to have you with us. " + when()
				: voyage.isResting() && voyage.homeward ? "Home again, and all hands alive. Have a look at what is left in the hold."
				: voyage.isResting() ? "We came all the way from " + from + ". Have a look at what we brought. We sail home in " + minutes(voyage.rest) + "."
				: "Welcome aboard! We are bound for " + goal + ", out of " + from + ".", usual());
		}
	}

	private void reply(String id) {
		if (crew.isAtWar() || crew.robbed) {
			Listening.end(player);
			return;
		}
		switch (id) {
			case ROB -> say("Pirate! Think again, there are " + crew.sailors().size() + " of us.", List.of(new TalkView.Reply(ROB_NOW, "Your cargo, or your lives."), new TalkView.Reply(BACK, "Only a joke. Never mind.")));
			case ROB_NOW -> rob();
			case TRADE -> trade();
			case BACK -> talk();
			case NEWS -> say(ports.news(player, voyage.from()), usual());
			case ALONG -> say(voyage.isResting() ? voyage.homeward ? "We are staying here for now." : "Stay on deck, then. We sail for " + ports.nameOf(voyage.home) + " in " + minutes(voyage.rest) + ", and it costs you nothing but your patience."
				: "You are standing on my deck already, so stay. " + when(), usual());
			case WORK -> say("There are black sails out there. Stay on board, or sail beside us, until we reach " + ports.nameOf(voyage.isResting() ? voyage.home : voyage.goal()) + ", and I will pay you " + Coins.silverWords(voyage.pay()) + ".",
				List.of(new TalkView.Reply(GUARD, "You have my word."), new TalkView.Reply(BACK, "Not today.")));
			case GUARD -> {
				if (!canHire()) return;
				trade.hire(voyage, player);
				say("Then keep your eyes on the horizon." + (voyage.isResting() ? " We cast off in " + minutes(voyage.rest) + "." : ""), usual());
			}
			default -> Listening.end(player);
		}
	}

	private boolean canHire() { return !voyage.hired.containsKey(player.getUUID()) && !Standing.isEnemy(player, voyage.civ) && (voyage.isResting() ? !voyage.homeward : voyage.left() > 300); }

	private List<TalkView.Reply> usual() {
		List<TalkView.Reply> replies = new ArrayList<>(List.of(new TalkView.Reply(TRADE, "Show me your goods."), new TalkView.Reply(ALONG, "Can I sail with you?"),
			new TalkView.Reply(NEWS, "What news from " + ports.nameOf(voyage.from()) + "?")));
		if (canHire()) replies.add(new TalkView.Reply(WORK, "Do you need a guard on board?"));
		replies.add(new TalkView.Reply(ROB, "Your cargo is mine now."));
		replies.add(FAREWELL);
		return replies;
	}

	private String when() {
		return voyage.isResting() ? "We cast off in " + minutes(voyage.rest) + "." : "We should reach " + ports.nameOf(voyage.goal()) + " in " + minutes((int) (voyage.left() / Crew.PACE)) + ".";
	}

	static String minutes(int ticks) {
		int minutes = Math.round(ticks / 1200f);
		return minutes < 1 ? "a moment" : minutes == 1 ? "a minute" : minutes + " minutes";
	}

	private void trade() {
		Listening.end(player);
		WanderingTrader trader = crew.trader();
		Market.mint(trader.getOffers());
		trader.getOffers().forEach(MerchantOffer::resetSpecialPriceDiff);
		Market.glut(player, trader.getOffers());
		EverydaySkills.discount(player, trader.getOffers());
		ports.price(trader.getOffers(), voyage.isResting() ? voyage.goal() : voyage.home, voyage.home);
		trader.setTradingPlayer(player);
		trader.openTradingScreen(player, trader.getDisplayName(), 1);
	}

	/** They only give in if they would lose. */
	private void rob() {
		Listening.end(player);
		if (crew.sailors().size() > SCARED + SeaTrade.friends(player)) {
			crew.attackedBy(player);
			return;
		}
		player.sendSystemMessage(crew.line("Take it, then. Every harbor will hear of this."));
		trade.rob(crew, player);
	}

	private void say(String words, List<TalkView.Reply> replies) {
		Listening.begin(player, crew.trader(), hasScreen);
		if (!hasScreen) {
			player.sendSystemMessage(crew.line(words));
			return;
		}
		ServerPlayNetworking.send(player, new Payloads.Talk(new TalkView(crew.trader().getId(), crew.trader().getDisplayName().getString(), "out of " + ports.nameOf(voyage.home), words, replies)));
	}
}
