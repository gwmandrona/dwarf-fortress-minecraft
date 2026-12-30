package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.alchemy.Lessons;
import io.github.gwmandrona.dfworlds.alchemy.Orders;
import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.story.Names;
import io.github.gwmandrona.dfworlds.story.StoryLevel;
import io.github.gwmandrona.dfworlds.story.TownPlan.Use;
import io.github.gwmandrona.dfworlds.ui.Payloads;
import io.github.gwmandrona.dfworlds.ui.TalkView;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.AABB;

/** Every town has somebody who knows a little alchemy: they teach it for silver, sell old recipes, and pay for a brew that they need. */
final class Apothecaries {
	private static final String TAG = "dfworlds.apothecary";
	private static final String TEACH = "alchemy.teach", LOOK = "alchemy.look", PAGE = "alchemy.page", FILL = "alchemy.fill";
	/** Where to find them, the best place first. */
	private static final List<Use> PLACES = List.of(Use.TEMPLE, Use.LIBRARY, Use.TAVERN, Use.MARKET, Use.HALL);
	private static final int SEARCH_DAYS = 1, REACH = 64;

	private Apothecaries() {}

	static boolean isApothecary(Entity entity) { return entity instanceof Villager && entity.entityTags().contains(TAG); }

	/** Traders have the numbers from 0 on. */
	private static int key(Town town) { return -1 - town.id(); }

	/** Called every second for each town with players in it. */
	static void visit(Town town) {
		if (town.race().equals("GOBLIN")) return;
		ServerLevel level = town.level();
		StoryLevel.PlacedSite place = town.place();
		int reach = place.plan().radius() + REACH;
		AABB around = new AABB(place.centerX() - reach, level.getMinY(), place.centerZ() - reach, place.centerX() + reach, level.getMaxY(), place.centerZ() + reach);
		List<Villager> here = level.getEntitiesOfClass(Villager.class, around, v -> v.isAlive() && isApothecary(v));
		if (!here.isEmpty()) {
			if (here.getFirst().hasHome()) Taverns.stayNear(here.getFirst(), here.getFirst().getHomePosition(), 3);
			return;
		}
		CivicData data = CivicData.of(level);
		long day = Faith.day(level);
		Long before = data.traderCame(key(town));
		BlockPos post = before != null && day - before < SEARCH_DAYS ? null : Bankers.post(town, PLACES, 9, 4);
		if (post != null && spawn(town, post) != null) data.traderComes(key(town), day);
	}

	static Villager spawn(Town town, BlockPos post) {
		Villager one = Taverns.employ(town, post, "Apothecary", TAG);
		if (one != null) one.setHomeTo(post, 4);
		return one;
	}

	static void approach(ServerPlayer player, Villager apothecary) {
		Town town = Taverns.townOf(player, apothecary);
		if (town == null) return;
		Listening.begin(player, apothecary, true);
		if (Standing.isEnemy(player, town.civ())) say(player, town, apothecary, "My cures are not for the enemies of my people.", List.of());
		else say(player, town, apothecary, greeting(player, town), replies(player, town));
	}

	private static String greeting(ServerPlayer player, Town town) {
		Orders.Order order = Orders.at(town.level(), town.id());
		return Orders.isFilled(player, order) ? "You did me a great service. What else do you want to know?"
			: "I need " + order.words() + ". " + order.reason() + " I pay " + Coins.silverWords(order.pay()) + ". Otherwise, I can teach you a thing or two.";
	}

	static List<TalkView.Reply> replies(ServerPlayer player, Town town) {
		List<TalkView.Reply> replies = new ArrayList<>();
		if (Orders.canFill(player, Orders.at(town.level(), town.id()))) replies.add(new TalkView.Reply(FILL, "I have what you need."));
		if (!Lessons.knowsAll(player)) replies.add(new TalkView.Reply(TEACH, "Teach me something. (" + Coins.silverWords(Lessons.price(player)) + ")"));
		if (Lessons.isRiddle(player, player.getMainHandItem())) replies.add(new TalkView.Reply(LOOK, "What is in this " + player.getMainHandItem().getHoverName().getString() + "? (" + Coins.silverWords(Lessons.LOOK) + ")"));
		replies.add(new TalkView.Reply(PAGE, "Sell me an old recipe. (" + Coins.silverWords(Lessons.PAGE) + ")"));
		return replies;
	}

	/** The id comes from the client, so nothing about it is certain. */
	static void reply(ServerPlayer player, Villager apothecary, String id) {
		Town town = Taverns.townOf(player, apothecary);
		if (town == null || Standing.isEnemy(player, town.civ())) return;
		String words = answer(player, town, id);
		if (words != null) say(player, town, apothecary, words, replies(player, town));
	}

	/** Does what the player asked for. Null if that makes no sense. */
	static String answer(ServerPlayer player, Town town, String id) {
		return switch (id) {
			case FILL -> {
				Orders.Order order = Orders.at(town.level(), town.id());
				if (!Orders.fill(player, order)) yield null;
				Money.give(player, Coins.silver(order.pay()));
				yield "Well made! Here are " + Coins.silverWords(order.pay()) + ".";
			}
			case TEACH -> {
				if (Lessons.knowsAll(player)) yield null;
				if (!Money.take(player, Coins.silver(Lessons.price(player)))) yield "Knowledge has its price. Come back when you can pay it.";
				yield Lessons.teach(player, new Random(player.getRandom().nextLong()));
			}
			case LOOK -> {
				if (!Lessons.isRiddle(player, player.getMainHandItem())) yield null;
				if (!Money.take(player, Coins.silver(Lessons.LOOK))) yield "I would have to burn a little of my best oil for that. Come back when you can pay it.";
				yield Lessons.explain(player, player.getMainHandItem());
			}
			case PAGE -> {
				if (!Money.take(player, Coins.silver(Lessons.PAGE))) yield "These are old and rare. Come back when you can pay it.";
				Purse.give(player, Lessons.page(town.level()));
				yield "Read it well. Whoever wrote it cannot answer questions any more.";
			}
			default -> null;
		};
	}

	private static void say(ServerPlayer player, Town town, Villager apothecary, String words, List<TalkView.Reply> replies) {
		if (!ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE)) {
			player.sendSystemMessage(Component.literal(words));
			return;
		}
		List<TalkView.Reply> all = new ArrayList<>(replies);
		all.add(new TalkView.Reply(TalkView.FAREWELL, "Farewell."));
		ServerPlayNetworking.send(player, new Payloads.Talk(new TalkView(apothecary.getId(), "Apothecary", "apothecary of " + Names.title(town.place().site().name()), words, all)));
	}
}
