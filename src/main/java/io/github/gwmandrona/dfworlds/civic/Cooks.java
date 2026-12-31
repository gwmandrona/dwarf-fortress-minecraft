package io.github.gwmandrona.dfworlds.civic;

import io.github.gwmandrona.dfworlds.coin.Coins;
import io.github.gwmandrona.dfworlds.coin.Money;
import io.github.gwmandrona.dfworlds.creature.Listening;
import io.github.gwmandrona.dfworlds.creature.Standing;
import io.github.gwmandrona.dfworlds.faith.Faith;
import io.github.gwmandrona.dfworlds.kitchen.Cookbook;
import io.github.gwmandrona.dfworlds.kitchen.Cookery;
import io.github.gwmandrona.dfworlds.kitchen.CooksPage;
import io.github.gwmandrona.dfworlds.kitchen.Orders;
import io.github.gwmandrona.dfworlds.kitchen.Recipe;
import io.github.gwmandrona.dfworlds.kitchen.Wanted;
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

/** Every town has a cook: they sell a plate of what the town is known for, teach how it is made, and pay for food when their own pot is not enough. */
final class Cooks {
	private static final String TAG = "dfworlds.cook";
	private static final String ORDER = "kitchen.order", PLATE = "kitchen.plate", TEACH = "kitchen.teach", SPECIALTY = "kitchen.specialty", PAGE = "kitchen.page";
	/** Silver. */
	static final int PLATE_PRICE = 3, LESSON = 5, SECRET = 10, PAGE_PRICE = 8;
	/** Where to find them, the best place first. */
	private static final List<Use> PLACES = List.of(Use.TAVERN, Use.HALL, Use.MARKET, Use.LIBRARY, Use.TEMPLE);
	private static final int SEARCH_DAYS = 1, REACH = 64;

	private Cooks() {}

	static boolean isCook(Entity entity) { return entity instanceof Villager && entity.entityTags().contains(TAG); }

	/** Traders have the numbers from 0 on, then come apothecaries and rune carvers. */
	private static int key(Town town) { return -2_000_000 - town.id(); }

	/** Called every second for each town with players in it. */
	static void visit(Town town) {
		if (town.race().equals("GOBLIN")) return;
		ServerLevel level = town.level();
		StoryLevel.PlacedSite place = town.place();
		int reach = place.plan().radius() + REACH;
		AABB around = new AABB(place.centerX() - reach, level.getMinY(), place.centerZ() - reach, place.centerX() + reach, level.getMaxY(), place.centerZ() + reach);
		List<Villager> here = level.getEntitiesOfClass(Villager.class, around, v -> v.isAlive() && isCook(v));
		if (!here.isEmpty()) {
			if (here.getFirst().hasHome()) Taverns.stayNear(here.getFirst(), here.getFirst().getHomePosition(), 3);
			return;
		}
		CivicData data = CivicData.of(level);
		long day = Faith.day(level);
		Long before = data.traderCame(key(town));
		BlockPos post = before != null && day - before < SEARCH_DAYS ? null : Bankers.post(town, PLACES, 15, 8);
		if (post != null && spawn(town, post) != null) data.traderComes(key(town), day);
	}

	static Villager spawn(Town town, BlockPos post) {
		Villager one = Taverns.employ(town, post, "Cook", TAG);
		if (one != null) one.setHomeTo(post, 4);
		return one;
	}

	static void approach(ServerPlayer player, Villager cook) {
		Town town = Taverns.townOf(player, cook);
		if (town == null) return;
		Listening.begin(player, cook, true);
		if (Standing.isEnemy(player, town.civ())) say(player, town, cook, "The enemies of my people can eat grass.", List.of());
		else say(player, town, cook, greeting(player, town), replies(player, town));
	}

	static Recipe specialty(Town town) { return Cookery.dishOf(town.level(), town.place(), town.race()); }

	private static String greeting(ServerPlayer player, Town town) {
		Wanted order = Orders.at(town.level(), town.id());
		Recipe dish = specialty(town);
		String proud = "Sit down! You have not been here until you have had our " + dish.title() + ". ";
		return Orders.isFilled(player, order) ? proud + dish.note() : proud + "And if you cook yourself: I need " + order.words() + ". " + order.reason() + " I pay " + Coins.silverWords(order.pay()) + ".";
	}

	private static List<Recipe> unknown(ServerPlayer player, Town town) { return Recipe.of(town.race()).stream().filter(r -> !Cookbook.knows(player, r)).toList(); }

	static List<TalkView.Reply> replies(ServerPlayer player, Town town) {
		List<TalkView.Reply> replies = new ArrayList<>();
		if (Orders.canFill(player, Orders.at(town.level(), town.id()))) replies.add(new TalkView.Reply(ORDER, "I have the food you need."));
		replies.add(new TalkView.Reply(PLATE, "A plate of it, please. (" + Coins.silverWords(PLATE_PRICE) + ")"));
		if (!Cookbook.knows(player, specialty(town))) replies.add(new TalkView.Reply(SPECIALTY, "How do you make it? (" + Coins.silverWords(SECRET) + ")"));
		if (!unknown(player, town).isEmpty()) replies.add(new TalkView.Reply(TEACH, "Teach me what your people cook. (" + Coins.silverWords(LESSON) + ")"));
		replies.add(new TalkView.Reply(PAGE, "Sell me a recipe from far away. (" + Coins.silverWords(PAGE_PRICE) + ")"));
		return replies;
	}

	/** The id comes from the client, so nothing about it is certain. */
	static void reply(ServerPlayer player, Villager cook, String id) {
		Town town = Taverns.townOf(player, cook);
		if (town == null || Standing.isEnemy(player, town.civ())) return;
		String words = answer(player, town, id);
		if (words != null) say(player, town, cook, words, replies(player, town));
	}

	/** Does what the player asked for. Null if that makes no sense. */
	static String answer(ServerPlayer player, Town town, String id) {
		return switch (id) {
			case ORDER -> {
				Wanted order = Orders.at(town.level(), town.id());
				if (!Orders.fill(player, order)) yield null;
				Money.give(player, Coins.silver(order.pay()));
				Standing.earn(player, town.civ(), 1);
				yield "It smells wonderful! Here are " + Coins.silverWords(order.pay()) + ". You saved my evening.";
			}
			case PLATE -> {
				if (!Money.take(player, Coins.silver(PLATE_PRICE))) yield "I would love to, but the butcher wants his money too.";
				Purse.give(player, Cookery.plate(town.level(), specialty(town).dish(List.of()), 1));
				yield "Eat it while it is hot. Cold, it is only half as good.";
			}
			case SPECIALTY -> {
				Recipe dish = specialty(town);
				if (Cookbook.knows(player, dish)) yield null;
				if (!Money.take(player, Coins.silver(SECRET))) yield "That secret has fed my family for years. Come back when you can pay for it.";
				Cookbook.learn(player, dish, "The cook tells you");
				yield "Come closer, and do not tell my neighbors: " + Cookbook.needs(dish) + ". That is all.";
			}
			case TEACH -> {
				List<Recipe> all = unknown(player, town);
				if (all.isEmpty()) yield null;
				if (!Money.take(player, Coins.silver(LESSON))) yield "Look over my shoulder as long as you like, but questions cost money.";
				Recipe dish = all.get(player.getRandom().nextInt(all.size()));
				Cookbook.learn(player, dish, "The cook shows you");
				yield Names.sentences(dish.title() + "! " + Cookbook.needs(dish) + ". " + dish.note());
			}
			case PAGE -> {
				if (!Money.take(player, Coins.silver(PAGE_PRICE))) yield "A trader left it as pay for a week of dinners. Come back when you can pay as much.";
				Random random = new Random(player.getRandom().nextLong());
				Purse.give(player, CooksPage.create(player, random));
				yield "I never got it right myself. Perhaps you will.";
			}
			default -> null;
		};
	}

	private static void say(ServerPlayer player, Town town, Villager cook, String words, List<TalkView.Reply> replies) {
		if (!ServerPlayNetworking.canSend(player, Payloads.Talk.TYPE)) {
			player.sendSystemMessage(Component.literal(words));
			return;
		}
		List<TalkView.Reply> all = new ArrayList<>(replies);
		all.add(new TalkView.Reply(TalkView.FAREWELL, "Farewell."));
		ServerPlayNetworking.send(player, new Payloads.Talk(new TalkView(cook.getId(), "Cook", "cook of " + Names.title(town.place().site().name()), words, all)));
	}
}
